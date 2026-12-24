"""Construye esfera_amanecer.bin (diseno B) sobre el contenedor de Nostalgic. No envia nada."""
import hashlib, zlib
from genera import *
import decodifica as D
from monta import monta
def lee_png(p):
    f=open(p,'rb').read(); i=8; z=b''
    while i<len(f):
        n=struct.unpack('>I',f[i:i+4])[0]; t=f[i+4:i+8]; d=f[i+8:i+8+n]; i+=12+n
        if t==b'IHDR': w,h,bd,ct,_,_,il=struct.unpack('>IIBBBBB',d); assert bd==8 and ct in(2,6) and not il
        if t==b'IDAT': z+=d
    c=3 if ct==2 else 4; return w,h,c,D.unfilter(zlib.decompress(z),h,w*c,c)
PW,PH,PC,PX=lee_png('disenos/piezas_B.png')
def rec(x,y,w,h): return [[tuple(PX[PC*((y+j)*PW+x+i):][:3]) for i in range(w)] for j in range(h)]
def cob(x,y,w,h): return [[(sum(p)+1)//3 for p in f] for f in rec(x,y,w,h)]
def ez(cab8,w,h,st,bpp,px):
    """cab8: cabecera ezip hasta antes de filas/bloques"""
    rows=min(128,h); nb=-(-h//rows); raws=[]
    for k in range(nb):
        a=k*rows; r=min(rows,h-a); raws.append(filtra(px[a*st:(a+r)*st],r,st,max(1,bpp//8),bpp==24))
    b=comprime(cab8+struct.pack('>HH',rows,nb),raws); assert crudo(b)==px; zlib_verifica(b)
    cf=2 if bpp==24 else 1; return envuelve(struct.pack('<II',cf|w<<10|h<<21,0)+bytes(4),b)
def color(w,h,px): return ez(bytes.fromhex('4c182000')+struct.pack('>HHI',w,h,0),w,h,3*w,24,px)
def mascara(c,rgb=(255,255,255)):
    """blanco con 16 niveles de transparencia, 4 bpp con paleta, como los numeros originales"""
    h,w=len(c),len(c[0]); st=(w*4+7)//8; o=bytearray()
    for f in c:
        q=[(v+8)//17 for v in f]+[0]; o+=bytes(q[2*i]<<4|q[2*i+1] for i in range(st))
    pal=b''.join(bytes((*rgb,17*k)) if k else bytes(4) for k in range(16))
    return ez(bytes.fromhex('43042000')+struct.pack('>HHHH',w,h,16,0)+pal,w,h,st,4,bytes(o))
def tinta(c,rgb):
    v=struct.pack('<H',rgb[0]*31//255<<11|rgb[1]*63//255<<5|rgb[2]*31//255); return color(len(c[0]),len(c),b''.join((v if a else b'\0\0')+bytes([a]) for f in c for a in f))
B4=[[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]]
def foto(R,alfa=None):
    o=bytearray()
    for y,f in enumerate(R):
        for x,(r,g,b) in enumerate(f):
            d=(B4[y&3][x&3]+.5)/16; q=lambda v,m:int(v*m/255+d) if 0<v<255 else (m if v else 0)
            o+=struct.pack('<H',q(r,31)<<11|q(g,63)<<5|q(b,31))+(alfa[3*(y*390+x)+2:][:1] if alfa else b'\xff')
    return color(390,450,bytes(o))
E=Esfera(open('esfera_nostalgic.bin','rb').read())
def pon(i,ims,w,h):
    s=E.sec(i); d=bytearray(s[2][:12]); n=1 if d[1]==0x0c and d[2]==0 else d[1]; assert n==len(ims),(hex(i),n); struct.pack_into('<HH',d,4,w,h); s[2]=E.une(bytes(d)+s[2][12:],ims)
AZ=(0x8f,0xdc,0xff)
pon(0x02000001,[foto(rec(0,0,390,450))],390,450)
g=[mascara(cob(400+70*i,0,58,134)) for i in range(10)]
for i in range(4): pon(0x03000000+i,g,58,134)
pon(0x03000004,[tinta(cob(400,150+34*i,180,30),AZ) for i in range(7)],180,30)
rayo,pie,fuego=(tinta(cob(700+30*i,210,22,22),AZ) for i in range(3))
pon(0x03000005,[rayo]*11,22,22); pon(0x02000003,[pie],22,22); pon(0x02000004,[fuego],22,22)
n=[mascara(cob(700+24*i,150,14,24)) for i in range(10)]; menos=mascara(cob(724,180,14,24))
pon(0x03000006,n,14,24); pon(0x03000007,n+[menos],14,24); pon(0x03000008,n,14,24); pon(0x02000002,[mascara(cob(700,180,20,24))],20,24)
for i in (0x07000001,0x07000002): s=E.sec(i); d=bytearray(s[2]); d[3]=0x12; s[2]=bytes(d)       # centrados, como la bateria
POS={0x02000001:(0,0),0x07000003:(53,84),0x07000004:(120,84),0x07000005:(212,84),0x07000006:(279,84),0x07000007:(105,43),0x07000008:(84,346),
     0x07000000:(95,374),0x02000003:(184,364),0x07000001:(195,392),0x02000004:(284,346),0x07000002:(295,374)}
for i in range(12):
    o=0x320+16*i; struct.pack_into('<HH',E.cab,o+4,*POS.pop(struct.unpack_from('<I',E.cab,o)[0]))
assert not POS
nom=b'Amanecer azul'; E.cab[0x68:0x88]=nom+bytes(32-len(nom))
ip=E.imagenes(E.prev)[0]; T=struct.unpack('>I',ip[8:12])[0]-4; alfa=crudo(ip[12:12+T])
c=monta(E.bytes(),'1026',2,'80'); E.prev=E.une(E.prev,[foto([[tuple(c[4*(y*390+x):][:3]) for x in range(390)] for y in range(450)],alfa)])
f=E.bytes(); open('esfera_amanecer.bin','wb').write(f)
# --- comprobacion independiente
X=Esfera(f); p=0x3e0+len(X.prev); k=0
for a,pos,d in X.secs:
    o,l=struct.unpack_from('<2I',X.cab,pos+8); assert (o,l)==(p,len(d)) and o%4==0; p+=l
    if a>>24!=7:
        for im in X.imagenes(d): zlib_verifica(im[12:12+struct.unpack('>I',im[8:12])[0]-4]); k+=1; w,h=struct.unpack('>HH',im[16:20]); v=struct.unpack('<I',im[:4])[0]; assert (v>>10&0x7ff,v>>21)==(w,h)==struct.unpack_from('<HH',d,4)
assert p==len(f); print('imagenes validas',k,'| bytes',len(f),'| sha256',hashlib.sha256(f).hexdigest())
L=D.lienzo(1190,450,(40,40,40))
for k,a in enumerate((('1026',2,'80'),('2058',6,'100','23456','1284'),('0734',5,'9','0','0'))): D.pega(L,(390,450,monta(f,*a)),400*k,0)
D.png('imagenes/_amanecer.png',1190,450,bytes(L[2]))
