"""Simulated watch to validate the sender without touching hardware.

It imitates the watch's side: LinkParams, checks the client's CHALLENGE with the same
formula reproduced from the capture, answers, asks for the file in chunks, checks the
SHA-256 and finally VALIDATES the received face (structure + zlib decompression of each
picture + Adler-32). If anything is off, it rejects it, just as the watch would.

Note: it validates what we know the firmware checks at the protocol and format level.
It can't guarantee that the real firmware doesn't make other internal checks; that is
why the definitive test is still sending it for real.
"""
import os
import struct
import hashlib
import hbt
import auth
import genera

OK = bytes.fromhex('000186a0')


class RelojFalso:
    def __init__(self, auth_version=4, block=965, window=19300, log=print):
        self.auth_version = auth_version
        self.block = block
        self.window = window
        self.log = log
        self.server_nonce = os.urandom(16)
        self.client_nonce = None
        self.buf = bytearray()
        self.size = None
        self.sha = None
        self.next_off = 0
        self.recibido = None
        self.ok = False
        self.done = False
        self.error = None

    def _tlv(self, sid, cid, items):
        self.log('       [reloj] -> %02X/%02X' % (sid, cid))
        return hbt.frame_tlv(sid, cid, items)

    def on_frame(self, fr):
        sid, cid = fr['sid'], fr['cid']
        d = hbt.tlv_dict(fr['body']) if cid != 0x06 else {}
        try:
            return self._dispatch(sid, cid, d, fr)
        except Exception as e:
            self.error = repr(e); self.done = True
            self.log('       [reloj] !! rechazado: %r' % e)
            return []

    def _dispatch(self, sid, cid, d, fr):
        if (sid, cid) == (0x01, 0x01):               # LinkParams request
            t5 = struct.pack('>H', self.auth_version) + self.server_nonce
            return [self._tlv(0x01, 0x01, [(0x01, b'\x02'), (0x02, struct.pack('>H', 980)),
                                           (0x03, struct.pack('>H', 1000)), (0x04, b'\x00\x00'),
                                           (0x05, t5)])]
        if (sid, cid) == (0x01, 0x16):
            return [self._tlv(0x01, 0x16, [(0x01, bytes.fromhex('0101'))])]
        if (sid, cid) == (0x01, 0x13):               # challenge from the client
            self.client_nonce = d[0x02][2:18]
            esp = auth.client_challenge(self.auth_version, self.server_nonce, self.client_nonce)
            if d.get(0x01) != esp:
                raise ValueError('desafio del cliente invalido (auth)')
            self.log('       [reloj] desafio del cliente verificado OK')
            resp = auth.expected_watch_response(self.auth_version, self.server_nonce, self.client_nonce)
            return [self._tlv(0x01, 0x13, [(0x01, resp)])]
        if (sid, cid) == (0x28, 0x02):               # announcement
            self.size = struct.unpack('>I', d[0x02])[0]
            self.buf = bytearray(self.size)
            return [self._tlv(0x28, 0x02, [(0x01, d[0x01]), (0x02, d[0x02]), (0x03, b'\x01'),
                                           (0x04, b'\x01'), (0x0a, bytes(8)), (0x7f, OK)]),
                    self._tlv(0x28, 0x03, [(0x01, b'\x01'), (0x02, b'\x03')])]
        if (sid, cid) == (0x28, 0x03):               # the client sends the SHA
            self.sha = d[0x03]
            return [self._tlv(0x28, 0x04, [(0x01, b'\x01'), (0x02, b'1.0.0\x00'),
                                           (0x03, struct.pack('>H', 30)), (0x04, b'\x00'),
                                           (0x05, struct.pack('>H', self.block)),
                                           (0x06, struct.pack('>I', self.window))])]
        if (sid, cid) == (0x28, 0x04):               # ack of the parameters -> ask for the 1st chunk
            return [self._pedir()]
        if (sid, cid) == (0x28, 0x06):               # data
            seq, off = fr['body'][1], struct.unpack('>I', fr['body'][2:6])[0]
            data = fr['body'][6:]
            self.buf[off:off + len(data)] = data
            self.next_off = max(self.next_off, off + len(data))
            if self.next_off >= self.size:
                return self._terminar()
            if self.next_off % self.window == 0:     # end of the chunk -> ask for the next one
                return [self._pedir()]
            return []
        if (sid, cid) == (0x28, 0x07):               # ack of the client's end
            return []
        if (sid, cid) == (0x27, 0x03):               # activate the face
            self.ok = True; self.done = True
            self.log('       [reloj] caratula instalada y activada')
            return [self._tlv(0x27, 0x05, [(0x01, d[0x01]), (0x02, d[0x02]), (0x03, b'\x01')]),
                    self._tlv(0x27, 0x03, [(0x01, d[0x01]), (0x02, d[0x02]), (0x04, b'\x00')])]
        return []

    def _pedir(self):
        ln = min(self.window, self.size - self.next_off)
        return self._tlv(0x28, 0x05, [(0x01, b'\x01'), (0x02, struct.pack('>I', self.next_off)),
                                      (0x03, struct.pack('>I', ln))])

    def _terminar(self):
        if hashlib.sha256(self.buf).digest() != self.sha:
            raise ValueError('SHA-256 del archivo recibido no coincide')
        self.recibido = bytes(self.buf)
        self._validar_caratula(self.recibido)
        self.log('       [reloj] archivo completo, SHA-256 OK, caratula valida')
        return [self._tlv(0x28, 0x07, [(0x01, b'\x01'), (0x02, b'\x01')])]

    def _validar_caratula(self, f):
        """Checks what the format requires: magic, tables and pictures."""
        if f[:4] != bytes.fromhex('5aa53412'):
            raise ValueError('magia de caratula incorrecta')
        E = genera.Esfera(f)
        assert E.bytes() == f, 'el contenedor no es coherente'
        n = 0
        for a, p, d in E.secs:
            if a >> 24 == 7:
                continue
            for im in E.imagenes(d):
                T = struct.unpack('>I', im[8:12])[0] - 4
                genera.zlib_verifica(im[12:12 + T])     # decompression + Adler-32
                n += 1
        im = E.imagenes(E.prev)[0]
        genera.zlib_verifica(im[12:12 + struct.unpack('>I', im[8:12])[0] - 4])
        self.log('       [reloj] %d imagenes descomprimidas y verificadas' % (n + 1))
