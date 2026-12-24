"""Dibuja una esfera .bin con valores de ejemplo -> RGBA 390x450"""
import struct, io, contextlib, decodifica as D
def monta(f,dig='1008',dia=4,bat='80',pasos='7645',kcal='328'):
    D.f=f; viejo=D.png; D.png=lambda *a:None; D.res.clear()
    # la vista previa puede cambiar de tamano: aqui solo se usan las demas imagenes
    for base,n in ((0x1c0,4),(0x200,9)):
        for i in range(n):
            a,z,o,s=struct.unpack_from('<4I',f,base+16*i); b=f[o:o+s]
            if b[1]!=0x0c or b[2]!=0:
                c=b[1]; p=12+4*c; r=[]
                for z in struct.unpack_from('<%dI'%c,b,12): r.append(D.decode(b[p+12:p+z])); p+=z
            else: r=[D.decode(b[24:])]
            D.res['%08x'%a]=r
    D.png=viejo; R=D.res; L=D.lienzo(390,450)
    defs={struct.unpack_from('<I',f,0x290+16*i)[0]:struct.unpack_from('<I',f,0x298+16*i)[0] for i in range(9)}
    val=dict(zip((0x07000003,0x07000004,0x07000005,0x07000006),map(int,dig))); val[0x07000007]=dia; val[0x07000008]=int(bat)//10
    txt={0x07000000:bat,0x07000001:pasos,0x07000002:kcal}
    for i in range(12):
        e,x,y=struct.unpack_from('<IHH',f,0x320+16*i)
        if e>>24==2: D.pega(L,R['%08x'%e][0],x,y); continue
        d=struct.unpack_from('<5I',f,defs[e]) if e in txt else struct.unpack_from('<4I',f,defs[e]); ims=R['%08x'%d[2]]
        if e in val: D.pega(L,ims[val[e]],x,y); continue
        m=[ims[int(c)] for c in txt[e]]+([R['%08x'%d[4]][0]] if d[4] else []); an=sum(k[0] for k in m)
        x-={0x10:an,0x11:0,0x12:an//2}[d[0]>>24]
        for k in m: D.pega(L,k,x,y); x+=k[0]
    return bytes(L[2])
