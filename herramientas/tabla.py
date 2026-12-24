"""tabla.py x.bin : lista las tablas de la cabecera de una esfera cualquiera."""
import sys,struct
f=open(sys.argv[1],'rb').read(); u=lambda o:struct.unpack_from('<I',f,o)[0]
print('len',hex(len(f)),'0x00..0x28',[hex(u(o)) for o in range(0,0x28,4)],f[0x28:0x48],f[0x68:0x88].rstrip(b'\0'))
h=u(0xac)
for o in range(0x88,min(h,0x1400),16): print('%04x'%o,' '.join('%08x'%u(p) for p in range(o,o+16,4)))
