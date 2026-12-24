# part of the firmware copied to RAM: find where it goes (0x1000xxxx / 0x1001xxxx)
import struct
b=open('sistema.bin','rb').read()
import re
c=[struct.unpack_from('<I',b,o)[0] for o in range(0,0x1cc00,4)]
print([hex(x) for x in c if 0x10000000<=x<0x10040000][:40])
print(hex(b.find(bytes.fromhex('10b50446'))))
