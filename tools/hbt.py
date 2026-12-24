"""Transport layer of the Honor/Huawei Link protocol (framing + TLV + CRC).

Frame format seen in the capture, matching Gadgetbridge:

    5A | length(u16 BE) | flag | sid | cid | body | CRC16

- length counts from the 'flag' byte to the end of the body (without 5A, length or CRC).
- CRC16/XMODEM (polynomial 0x1021, init 0) over everything from 5A to the end of the body.
- flag = 0x00 in a single frame. When fragmented: 1 first, 2 middle, 3 last.
- body = TLV, except raw commands (e.g. 0x28/0x06 carries binary data).

This module only builds and reads bytes; it doesn't talk to any device.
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
    """items: list or dict of (tag -> bytes). Value None -> empty."""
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


# ---- frames -----------------------------------------------------------
MAGIC = 0x5A


def frame(sid, cid, body, flag=0x00):
    inner = bytes([flag, sid, cid]) + body
    head = bytes([MAGIC]) + struct.pack('>H', len(inner)) + inner
    return head + struct.pack('>H', crc16(head))


def frame_tlv(sid, cid, items):
    return frame(sid, cid, tlv_encode(items))


def parse(buf):
    """Extracts whole frames from 'buf'. Returns (list_of_frames, rest).
    Each frame: dict(sid,cid,flag,body,raw)."""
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
