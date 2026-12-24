"""Minimal btsnoop reader: HCI ACL -> L2CAP -> RFCOMM / ATT. It only reads, sends nothing."""
import struct, collections, datetime, sys

EPOCH = 0x00DCDDB30F2F8000  # microseconds between year 0 and 1970
WATCH = '00:00:00:00:00:00'  # put your watch's Bluetooth address here


def records(path):
    with open(path, 'rb') as f:
        data = f.read()
    assert data[:8] == b'btsnoop\0', 'no es btsnoop'
    pos = 16
    while pos + 24 <= len(data):
        orig, incl, flags, drops, ts = struct.unpack('>IIIIq', data[pos:pos + 24])
        pos += 24
        pkt = data[pos:pos + incl]
        pos += incl
        if len(pkt) < incl:
            break
        yield (ts - EPOCH) / 1e6, flags & 1, orig, pkt  # flags&1: 1 = received


def t(ts):
    return datetime.datetime.fromtimestamp(ts, datetime.timezone.utc).strftime('%H:%M:%S.%f')[:-3]


def mac(b):
    return ':'.join('%02X' % x for x in b[::-1])


class Decoder:
    """Yields events (ts, rx, type, info, payload)."""

    def __init__(self):
        self.handles = {}
        self.enc = []
        self.frag = {}
        self.chan = {}      # (handle, cid, direction) -> psm ; direction 0 = sent
        self.pending = {}
        self.truncated = 0
        self.n = 0

    def run(self, path):
        for ts, rx, orig, p in records(path):
            self.n += 1
            if orig != len(p):
                self.truncated += 1
            if not p:
                continue
            if p[0] == 4:
                self.event(ts, p[1:])
            elif p[0] == 2 and len(p) >= 5:
                hf, ln = struct.unpack('<HH', p[1:5])
                h, pb, body = hf & 0xFFF, (hf >> 12) & 3, p[5:]
                key = (h, rx)
                if pb == 1:
                    if key in self.frag:
                        self.frag[key] += body
                else:
                    self.frag[key] = bytearray(body)
                buf = self.frag.get(key)
                if buf is None or len(buf) < 4:
                    continue
                l2, cid = struct.unpack('<HH', buf[:4])
                if len(buf) >= l2 + 4:
                    del self.frag[key]
                    yield from self.l2cap(ts, rx, h, cid, bytes(buf[4:4 + l2]))

    def event(self, ts, e):
        if e[0] == 0x03 and e[2] == 0:                       # Connection Complete
            self.handles[struct.unpack('<H', e[3:5])[0] & 0xFFF] = (mac(e[5:11]), 'BR/EDR')
        elif e[0] == 0x3E and e[2] in (0x01, 0x0A) and e[3] == 0:  # LE (Enhanced) Connection Complete
            self.handles[struct.unpack('<H', e[4:6])[0] & 0xFFF] = (mac(e[8:14]), 'LE')
        elif e[0] in (0x08, 0x59) and e[2] == 0:             # Encryption Change
            self.enc.append((ts, struct.unpack('<H', e[3:5])[0] & 0xFFF, e[5]))

    def l2cap(self, ts, rx, h, cid, d):
        if cid == 1:
            pos = 0
            while pos + 4 <= len(d):
                code, ident, ln = struct.unpack('<BBH', d[pos:pos + 4])
                b = d[pos + 4:pos + 4 + ln]
                pos += 4 + ln
                if code == 2 and len(b) >= 4:
                    psm, scid = struct.unpack('<HH', b[:4])
                    self.pending[(h, scid, rx)] = psm
                elif code == 3 and len(b) >= 8:
                    dcid, scid, res, _ = struct.unpack('<HHHH', b[:8])
                    psm = self.pending.get((h, scid, 1 - rx))
                    if res == 0 and psm is not None:
                        # the one that asked (1-rx) sends to dcid; the other sends to scid
                        self.chan[(h, dcid, 1 - rx)] = psm
                        self.chan[(h, scid, rx)] = psm
            return
        if cid == 4:
            yield ts, rx, 'ATT', (h, d[0] if d else -1), d
            return
        psm = self.chan.get((h, cid, rx))
        if psm == 3 and len(d) >= 4:
            addr, ctrl = d[0], d[1]
            dlci, ftype, pf = addr >> 2, ctrl & 0xEF, ctrl & 0x10
            if d[2] & 1:
                ln, off = d[2] >> 1, 3
            else:
                ln, off = (d[2] >> 1) | (d[3] << 7), 4
            if ftype == 0xEF and pf and dlci:   # UIH with a credits byte
                off += 1
            yield ts, rx, 'RFCOMM', (h, dlci, ftype), d[off:off + ln]
        else:
            yield ts, rx, 'L2CAP', (h, cid, psm), d


if __name__ == '__main__':
    dec = Decoder()
    agg = collections.OrderedDict()
    first = last = None
    for ts, rx, kind, info, pl in dec.run(sys.argv[1]):
        first = first or ts
        last = ts
        a = agg.setdefault((kind, info, rx), [0, 0, ts, ts, 0])
        a[0] += 1; a[1] += len(pl); a[3] = ts; a[4] = max(a[4], len(pl))
    print('registros', dec.n, 'truncados', dec.truncated, 'de', t(first), 'a', t(last))
    print('conexiones', {hex(k): v for k, v in dec.handles.items()})
    print('cifrado', [(t(a), hex(b), c) for a, b, c in dec.enc])
    for (kind, info, rx), (n, by, a, b, mx) in agg.items():
        dev = dec.handles.get(info[0], ('?', '?'))[0]
        print(f"{'<-' if rx else '->'} {kind:7} {str(info):18} {dev} n={n:5} bytes={by:8} max={mx:5} {t(a)}..{t(b)}")
