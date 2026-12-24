import struct
import decodifica as D
f=open('captura2/801053298_qxzhzn.2.0.0.bin','rb').read()
def seccion(o,l):
    b=f[o:o+l]; n=b[1]; z=struct.unpack_from('<%dI'%n,b,12); p=12+4*n; r=[]
    for k in z: r.append(D.decode(b[p+12:p+k])); p+=k
    return r
ims=seccion(0x1e200,0x70a0); L=D.lienzo(9*76,2*76+190,(40,40,60))
for i,im in enumerate(ims): D.pega(L,im,2+76*(i%9),2+76*(i//9))
x=2
for o,l in((0x25e30,0xaf8),(0x252a0,0xb90)):
    for im in seccion(o,l): D.pega(L,im,x%680,160+30*(x//680)); x+=im[0]+3
for i,im in enumerate(seccion(0x26928,0x1348)): D.pega(L,im,2+72*(i%9),240+26*(i//9))
D.png('tiempo.png',L[0],L[1],bytes(L[2]))
