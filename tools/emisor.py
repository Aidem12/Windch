"""Sender of faces for the Honor/Huawei watch (reactive state machine).

Reproduces the sequence seen in the capture:
  LinkParams 01/01 -> Auth 01/13 -> transfer (28/02,03,04,05,06,07) -> activate 27/03.

It is transport-AGNOSTIC: it produces frame bytes and consumes frames already parsed.
Whoever drives it decides the channel. The simulation (simular.py) connects it to a
fake watch on the PC. The REAL transport over Bluetooth RFCOMM is in transporte_real.py
and is NOT used here.
"""
import hashlib
import struct
import hbt
import auth

OK = bytes.fromhex('000186a0')          # "correct" result code (tag 0x7f)


def _u16(v):
    return struct.pack('>H', v)


def _u32(v):
    return struct.pack('>I', v)


class Emisor:
    def __init__(self, face, face_id, version, auth_version=4, log=print):
        self.face = face
        self.id = face_id.encode() if isinstance(face_id, str) else face_id
        self.version = version.encode() if isinstance(version, str) else version
        self.full_id = self.id + b'_' + self.version
        self.sha = hashlib.sha256(face).digest()
        self.auth_version = auth_version
        self.log = log
        self.server_nonce = None
        self.client_nonce = auth.make_client_nonce()
        self.block = 965
        self.estado = 'inicio'
        self.done = False
        self.ok = False
        self.error = None

    # -- sending helpers
    def _tlv(self, sid, cid, items):
        self.log('  -> %02X/%02X %s' % (sid, cid, self._fmt(items)))
        return hbt.frame_tlv(sid, cid, items)

    @staticmethod
    def _fmt(items):
        return ' '.join('%02x=%s' % (t, (v or b'').hex()) for t, v in items)

    # -- start
    def start(self):
        self.estado = 'linkparams'
        return [self._tlv(0x01, 0x01, [(0x01, b''), (0x02, b''), (0x03, b''),
                                       (0x04, b''), (0x7b, bytes.fromhex('0100'))])]

    # -- reaction to each incoming frame
    def on_frame(self, fr):
        sid, cid, d = fr['sid'], fr['cid'], hbt.tlv_dict(fr['body']) if fr['cid'] != 0x06 else {}
        self.log('  <- %s %s' % (hbt.fmt(fr), self._fmt(list(d.items())) if d else fr['body'][:12].hex()))
        try:
            return self._dispatch(sid, cid, d, fr)
        except Exception as e:                       # controlled failure, never sends garbage
            self.error = repr(e); self.done = True
            self.log('  !! error en emisor: %r' % e)
            return []

    def _dispatch(self, sid, cid, d, fr):
        if (sid, cid) == (0x01, 0x01):               # LinkParams from the watch
            t5 = d[0x05]
            self.auth_version = struct.unpack('>H', t5[:2])[0] or self.auth_version
            self.server_nonce = t5[2:18]
            # 01/16: link confirmation (seen in the capture)
            return [self._tlv(0x01, 0x16, [(0x01, b'')])] + self._enviar_auth()
        if (sid, cid) == (0x01, 0x16):
            return []                                # ack from the watch, nothing to do
        if (sid, cid) == (0x01, 0x13):               # auth answer from the watch
            esp = auth.expected_watch_response(self.auth_version, self.server_nonce, self.client_nonce)
            if d.get(0x01) != esp:
                raise ValueError('la respuesta de auth del reloj no cuadra')
            self.log('  [auth] respuesta del reloj verificada OK')
            self.estado = 'anunciar'
            return self._anunciar()
        if (sid, cid) == (0x28, 0x02):               # ack of the announcement
            if d.get(0x04) not in (b'\x01', None):
                raise ValueError('el reloj rechazo el anuncio')
            return []
        if (sid, cid) == (0x28, 0x03):               # the watch asks for the hash
            return [self._tlv(0x28, 0x03, [(0x01, b'\x01'), (0x03, self.sha)])]
        if (sid, cid) == (0x28, 0x04):               # parameters (block size)
            if 0x05 in d:
                self.block = struct.unpack('>H', d[0x05])[0]
            return [self._tlv(0x28, 0x04, [(0x7f, OK), (0x01, b'\x01')])]
        if (sid, cid) == (0x28, 0x05):               # request for a chunk
            off = struct.unpack('>I', d[0x02])[0]
            ln = struct.unpack('>I', d[0x03])[0]
            return self._enviar_tramo(off, ln)
        if (sid, cid) == (0x28, 0x07):               # end of the transfer
            self.estado = 'activar'
            return [self._tlv(0x28, 0x07, [(0x7f, OK), (0x01, b'\x01')]),
                    self._tlv(0x27, 0x03, [(0x01, self.id), (0x02, self.version),
                                           (0x03, b'\x01'), (0x04, b'')])]
        if (sid, cid) == (0x27, 0x05):               # result of the activation
            return []
        if (sid, cid) == (0x27, 0x03):               # final confirmation
            self.ok = d.get(0x04) == b'\x00'
            self.done = True
            self.log('  [fin] activacion %s' % ('OK' if self.ok else 'fallida'))
            return []
        return []

    def _enviar_auth(self):
        reto = auth.client_challenge(self.auth_version, self.server_nonce, self.client_nonce)
        nonce = auth.challenge_msg(self.auth_version)[:2] + self.client_nonce  # authVersion + clientNonce
        self.estado = 'auth'
        return [self._tlv(0x01, 0x13, [(0x01, reto), (0x02, nonce)])]

    def _anunciar(self):
        return [self._tlv(0x28, 0x02, [(0x01, self.full_id), (0x02, _u32(len(self.face))),
                                       (0x03, b'\x01'), (0x05, self.id),
                                       (0x06, self.version), (0x0a, b'')])]

    def _enviar_tramo(self, off, ln):
        out = []
        fin = min(off + ln, len(self.face))
        seq = 0
        p = off
        while p < fin:
            trozo = self.face[p:min(p + self.block, fin)]
            body = b'\x01' + bytes([seq & 0xFF]) + _u32(p) + trozo
            out.append(hbt.frame(0x28, 0x06, body))
            p += len(trozo); seq += 1
        self.log('  -> 28/06 x%d  (offset %d..%d)' % (len(out), off, fin))
        return out
