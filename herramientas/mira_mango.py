import struct,sys
import decodifica as D
f=open('captura2/801053298_qxzhzn.2.0.0.bin','rb').read(); u=lambda o:struct.unpack_from('<I',f,o)[0]
def entradas(o,n): return {u(o+16*i):(u(o+16*i+8),u(o+16*i+12)) for i in range(n)}
ims=entradas(0x2d8,7); 
L=D.lienzo(800,450); 
pv=u(0xac); b=f[pv:]; D.pega(L,D.decode(b[24:]),0,0)
o,l=ims[0x02000000]; D.pega(L,D.decode(f[o+24:o+l]),410,0)
D.png(sys.argv[1],800,450,bytes(L[2]))
n,o=u(0xb0),u(0xb4)
lst=[]
for i in range(n):
    e=u(o+16*i+8); lst.append('%08x@%d,%d'%(u(e),*struct.unpack_from('<HH',f,e+4)))
print(' '.join(lst))
print('0x9 comp'); 
print('grupos', [hex(u(0xb0+4*k)) for k in range(-1,42)])
