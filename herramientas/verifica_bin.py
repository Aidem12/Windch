"""Comprueba un .bin hecho por la app con el codigo independiente de Python (zlib con ventana de 8 KB). Uso: verifica_bin.py x.bin [vista.png]"""
import sys,os; os.chdir(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0,'.')
from genera import *
import decodifica as D
from monta import monta
def revisa(f):
    X=Esfera(f); ref=Esfera(open('esfera_nostalgic.bin','rb').read()); p=0x3e0; k=0; o=struct.unpack_from('<I',f,0xac)[0]; assert o==p
    dif=[i for i in range(0x3e0) if X.cab[i]!=ref.cab[i]]
    ok=set(range(0x68,0x88))
    for a,pos,d in X.secs: ok|=set(range(pos+8,pos+16))
    for i in range(12): ok|=set(range(0x324+16*i,0x328+16*i))
    assert set(dif)<=ok,('cabecera',[hex(i) for i in set(dif)-ok])
    p+=len(X.prev)
    for (a,pos,d),(ra,_,rd) in zip([(0,0,X.prev)]+X.secs,[(0,0,ref.prev)]+ref.secs):
        assert a==ra
        if pos: o,l=struct.unpack_from('<2I',X.cab,pos+8); assert (o,l)==(p,len(d)) and o%4==0,hex(a); p+=l
        if a>>24==7: assert d[:3]==rd[:3] and d[4:]==rd[4:] and d[3] in(0x10,0x11,0x12,rd[3]); continue
        assert d[:4]==rd[:4]; ims=X.imagenes(d); assert struct.unpack_from('<I',d,8)[0]==sum(map(len,ims)) and len(ims)==len(ref.imagenes(rd))
        for im in ims:
            n=struct.unpack('>I',im[8:12])[0]; assert len(im)==12+n-4+(-(n-4)%4),'tamano'; zlib_verifica(im[12:12+n-4]); k+=1
            w,h=struct.unpack('>HH',im[16:20]); v=struct.unpack('<I',im[:4])[0]; assert (v>>10&0x7ff,v>>21)==(w,h)==struct.unpack_from('<HH',d,4)
    assert p==len(f); return k
if __name__=='__main__':
    f=open(sys.argv[1],'rb').read(); print(os.path.basename(sys.argv[1]),len(f),'bytes, imagenes validas:',revisa(f))
    if len(sys.argv)>2:
        L=D.lienzo(1190,450,(40,40,40))
        for i,a in enumerate((('1026',2,'80'),('2058',6,'100','23456','1284'),('0734',5,'9','0','0'))): D.pega(L,(390,450,monta(f,*a)),400*i,0)
        D.png(sys.argv[2],1190,450,bytes(L[2]))
