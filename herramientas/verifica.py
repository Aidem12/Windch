import hashlib
from genera import *
import decodifica
from monta import monta
f=open('esfera_nostalgic.bin','rb').read(); g=open('esfera_azul.bin','rb').read(); A,B=Esfera(f),Esfera(g)
# control: monta() reproduce la vista previa original
def px(E):
    im=E.imagenes(E.prev)[0]; T=struct.unpack('>I',im[8:12])[0]-4; return decodifica.decode(im[12:12+T])[2]
def igual(a,b): return 100*sum(max(abs(a[4*i+c]-b[4*i+c]) for c in range(3))<=8 for i in range(175500))/175500
print('monta(original) = su vista previa: %.2f %%'%igual(monta(f),px(A)),'| nueva: %.2f %%'%igual(monta(g),px(B)))
n=0; p=0x3e0+len(B.prev)
for a,pos,d in B.secs:
    o,l=struct.unpack_from('<2I',B.cab,pos+8); assert (o,l)==(p,len(d)) and o%4==0; p+=l
    if a>>24!=7:
        ims=B.imagenes(d); assert B.une(d,ims)==d
        for im in ims: T=struct.unpack('>I',im[8:12])[0]-4; assert (T+3)//4*4==len(im)-12; zlib_verifica(im[12:12+T]); n+=1
im=B.imagenes(B.prev)[0]; zlib_verifica(im[12:12+struct.unpack('>I',im[8:12])[0]-4]); n+=1
assert p==len(g)
print('imagenes validas',n,'secciones contiguas hasta el final: si; tamano',len(f),'->',len(g))
dif=[a for (a,_,d),(_,_,e) in zip(A.secs,B.secs) if d!=e]; print('secciones cambiadas:',['%08x'%x for x in dif],'+ vista previa')
print('cabecera: bytes distintos fuera de nombre y tabla:',[hex(i) for i in range(0x3e0) if f[i]!=g[i] and not 0x68<=i<0x88 and not 0x1c0<=i<0x320])
print('SHA-256',hashlib.sha256(g).hexdigest())
L=decodifica.lienzo(1200,450,(40,40,40)); decodifica.pega(L,(390,450,px(A)),0,0); decodifica.pega(L,(390,450,px(B)),400,0); decodifica.pega(L,(390,450,monta(g,'2359',6,'30','12034','561')),800,0)
decodifica.png('imagenes/_original_y_azul.png',1200,450,bytes(L[2]))
