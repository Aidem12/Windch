"""Descompresor experimental de las imagenes de la esfera (deflate con tabla Huffman compartida entre bloques)."""
import struct
LB=[3,4,5,6,7,8,9,10,11,13,15,17,19,23,27,31,35,43,51,59,67,83,99,115,131,163,195,227,258]
LE=[0]*8+[1]*4+[2]*4+[3]*4+[4]*4+[5]*4+[0]
DB=[1,2,3,4,5,7,9,13,17,25,33,49,65,97,129,193,257,385,513,769,1025,1537,2049,3073,4097,6145,8193,12289,16385,24577]
DE=[0,0,0,0]+[i//2 for i in range(2,28)]
class Bits:
    def __init__(s,b,p=0): s.b=b;s.p=p*8
    def get(s,n):
        v=0
        for i in range(n):
            v|=(s.b[s.p>>3]>>(s.p&7)&1)<<i; s.p+=1
        return v
def huff(L):
    cnt=[0]*16
    for l in L: cnt[l]+=1
    cnt[0]=0; code=0; nxt=[0]*16
    for i in range(1,16): code=(code+cnt[i-1])<<1; nxt[i]=code
    left=1
    for i in range(1,16): left=left*2-cnt[i]
    d={}
    for s,l in enumerate(L):
        if l: d[(l,nxt[l])]=s; nxt[l]+=1
    return d,left
def sym(br,d):
    c=0
    for l in range(1,16):
        c=c<<1|br.get(1)
        if (l,c) in d: return d[(l,c)]
    raise ValueError('codigo invalido bit %d'%br.p)
def tables(b,p,info=None):
    br=Bits(b,p); hl=br.get(5)+257; hd=br.get(5)+1; hc=br.get(4)+4
    cl=[0]*19
    for i in [16,17,18,0,8,7,9,6,10,5,11,4,12,3,13,2,14,1,15][:hc]: cl[i]=br.get(3)
    cd,left=huff(cl); L=[]
    while len(L)<hl+hd:
        s=sym(br,cd)
        if s<16: L.append(s)
        elif s==16: L+=[L[-1]]*(3+br.get(2))
        elif s==17: L+=[0]*(3+br.get(3))
        else: L+=[0]*(11+br.get(7))
    ld,l1=huff(L[:hl]); dd,l2=huff(L[hl:hl+hd])
    if info is not None: info.update(hl=hl,hd=hd,hc=hc,sobrantes=(left,l1,l2),exacto=len(L)==hl+hd,fin=(br.p+7)//8,eob=L[256])
    return ld,dd
def inflate(b,p,ld,dd,limit):
    br=Bits(b,p); fin=br.get(1); assert br.get(2)==2,'BTYPE'; out=bytearray()
    while len(out)<limit:
        s=sym(br,ld)
        if s<256: out.append(s)
        elif s==256: break
        else:
            s-=257; n=LB[s]+br.get(LE[s]); k=sym(br,dd); d=DB[k]+br.get(DE[k])
            if d>len(out): raise ValueError('distancia %d > %d'%(d,len(out)))
            for _ in range(n): out.append(out[-d])
    return bytes(out),(br.p+7)//8
def header(b):
    typ,bpp,pal=b[0],b[1],b[2]; w,h=struct.unpack_from('>HH',b,4); p=8; palette=None
    if typ==0x43:
        n=struct.unpack_from('>H',b,8)[0]; p=12; palette=[tuple(b[p+4*i:p+4*i+4]) for i in range(n)]; p+=4*n
    else: p=12
    rows,nb=struct.unpack_from('>HH',b,p); p+=4
    offs=[x-4 for x in struct.unpack_from('>%dI'%nb,b,p)]; p+=4*nb
    return dict(tipo=typ,bpp=bpp,w=w,h=h,palette=palette,rows=rows,nb=nb,offs=offs,data=p)
