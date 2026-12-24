"""Capa de transporte del protocolo Honor/Huawei Link (framing + TLV + CRC).

Formato de trama observado en la captura y coincidente con Gadgetbridge:

    5A | long(u16 BE) | flag | sid | cid | cuerpo | CRC16

- long cuenta desde el byte 'flag' hasta el final del cuerpo (sin 5A, long ni CRC).
- CRC16/XMODEM (polinomio 0x1021, init 0) sobre todo desde 5A hasta el final del cuerpo.
- flag = 0x00 en trama unica. En fragmentacion: 1 primero, 2 intermedio, 3 ultimo.
- cuerpo = TLV, salvo comandos crudos (p. ej. 0x28/0x06 lleva datos binarios).

Este modulo solo arma y lee bytes; no habla con ningun dispositivo.
"""
import struct


def crc16(b, c=0):
    for x in b:
        c ^= x << 8
        for _ in range(8):
            c = ((c << 1) ^ 0x1021) & 0xFFFF if c & 0x8000 else (c << 1) & 0xFFFF
    return c


# ---- TLV --------------------------------------------------------------
def _varint(n):
    if n < 0x80:
        return bytes([n])
    out = []
    while n:
        out.append(n & 0x7F)
        n >>= 7
    out = out[::-1]
    return bytes([x | 0x80 for x in out[:-1]] + [out[-1]])


def tlv_encode(items):
    """items: lista o dict de (tag -> bytes). Valor None -> vacio."""
    if isinstance(items, dict):
        items = items.items()
    out = bytearray()
    for tag, val in items:
        val = val or b''
        out += bytes([tag]) + _varint(len(val)) + val
    return bytes(out)


def tlv_decode(b):
    out = []
    p = 0
    while p < len(b):
        tag = b[p]; p += 1
        ln = 0
        while True:
            v = b[p]; p += 1
            ln = (ln << 7) | (v & 0x7F)
            if not v & 0x80:
                break
        out.append((tag, b[p:p + ln])); p += ln
    return out


def tlv_dict(b):
    return {t: v for t, v in tlv_decode(b)}


# ---- tramas -----------------------------------------------------------
MAGIC = 0x5A


def frame(sid, cid, body, flag=0x00):
    inner = bytes([flag, sid, cid]) + body
    head = bytes([MAGIC]) + struct.pack('>H', len(inner)) + inner
    return head + struct.pack('>H', crc16(head))


def frame_tlv(sid, cid, items):
    return frame(sid, cid, tlv_encode(items))


def parse(buf):
    """Extrae tramas completas de 'buf'. Devuelve (lista_de_tramas, resto).
    Cada trama: dict(sid,cid,flag,body,raw)."""
    out = []
    i = 0
    while i + 5 <= len(buf):
        if buf[i] != MAGIC:
            i += 1
            continue
        ln = struct.unpack('>H', buf[i + 1:i + 3])[0]
        total = 3 + ln + 2
        if i + total > len(buf):
            break
        raw = buf[i:i + total]
        if crc16(raw[:-2]) != struct.unpack('>H', raw[-2:])[0]:
            i += 1
            continue
        out.append(dict(flag=raw[3], sid=raw[4], cid=raw[5], body=raw[6:-2], raw=raw))
        i += total
    return out, buf[i:]


def fmt(fr):
    return '%02X/%02X' % (fr['sid'], fr['cid'])
