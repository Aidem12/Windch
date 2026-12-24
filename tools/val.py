import struct,re
b=open('sistema.bin','rb').read(); B=0x12026000
for v in (0x1118,0x1119,0x1120,0x1108,0x1310,0x3130):
    print(hex(v),[hex(m.start()+B) for m in re.finditer(re.escape(struct.pack('<H',v)),b[:0x3f0000]) if m.start()%2==0][:40])
    print('  tabla',[hex(m.start()+B) for m in re.finditer(re.escape(struct.pack('<I',v)),b) if m.start()%4==0][:20])
