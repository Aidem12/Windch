"""Generador: comprime imagenes al formato de la esfera y reconstruye el .bin. No se comunica con ningun dispositivo."""
import struct, zlib, heapq
from ezip import *
import decodifica
ORDEN_CL=[16,17,18,0,8,7,9,6,10,5,11,4,12,3,13,2,14,1,15]
class W:
    def __init__(s): s.o=bytearray(); s.a=0; s.n=0
    def bits(s,v,n):
        s.a|=v<<s.n; s.n+=n
        while s.n>=8: s.o.append(s.a&255); s.a>>=8; s.n-=8
    def huff(s,c): s.bits(*c)
    def fin(s,al=1):
        if s.n: s.o.append(s.a&255); s.a=0; s.n=0
        while len(s.o)%al: s.o.append(0)
def longitudes(fr,maxl):
    """Huffman completo con longitud limitada"""
    fr=list(fr); u=[i for i,x in enumerate(fr) if x]
    for i in range(len(fr)):                       # al menos dos simbolos -> tabla completa
        if len(u)>=2: break
        if i not in u: fr[i]=1; u.append(i)
    while True:
        hp=[(fr[i],i,(i,)) for i in u]; heapq.heapify(hp); L=[0]*len(fr)
        while len(hp)>1:
            a=heapq.heappop(hp); b=heapq.heappop(hp)
            for i in a[2]+b[2]: L[i]+=1
            heapq.heappush(hp,(a[0]+b[0],min(a[1],b[1]),a[2]+b[2]))
        if max(L)<=maxl: return L
        for i in u: fr[i]=fr[i]//2+1
def codigos(L):
    d,left=huff(L); assert left==0,'tabla incompleta'
    r={}
    for (l,c),s in d.items(): r[s]=(int(bin(c)[2:].zfill(l)[::-1],2),l)
    return r
def tokens_std(z):
    """tokens LZ77 de un flujo deflate estandar de zlib"""
    br=Bits(z); FL=huff([8]*144+[9]*112+[7]*24+[8]*8)[0]; FD=huff([5]*32)[0]
    while True:
        fin=br.get(1); t=br.get(2)
        if t==0:
            br.p=(br.p+7)//8*8; n=br.get(16); br.get(16)
            for _ in range(n): yield br.get(8),0
        else:
            if t==1: ld,dd=FL,FD
            else:
                ld,dd,br.p=tablas_bits(z,br.p)
            while True:
                s=sym(br,ld)
                if s<256: yield s,0
                elif s==256: break
                else: s-=257; L=LB[s]+br.get(LE[s]); k=sym(br,dd); yield L,DB[k]+br.get(DE[k])
        if fin: return
def tablas_bits(b,bit):
    br=Bits(b); br.p=bit; hl=br.get(5)+257; hd=br.get(5)+1; hc=br.get(4)+4; cl=[0]*19
    for i in ORDEN_CL[:hc]: cl[i]=br.get(3)
    cd=huff(cl)[0]; L=[]
    while len(L)<hl+hd:
        s=sym(br,cd)
        if s<16: L.append(s)
        elif s==16: L+=[L[-1]]*(3+br.get(2))
        elif s==17: L+=[0]*(3+br.get(3))
        else: L+=[0]*(11+br.get(7))
    return huff(L[:hl])[0],huff(L[hl:])[0],br.p
def cod_len(L):
    s=next(i for i in range(28,-1,-1) if LB[i]<=L) if L<258 else 28; return s+257,L-LB[s],LE[s]
def cod_dist(d):
    s=next(i for i in range(29,-1,-1) if DB[i]<=d); return s,d-DB[s],DE[s]
def rle(L):
    out=[];i=0
    while i<len(L):
        j=i
        while j<len(L) and L[j]==L[i]: j+=1
        n=j-i; v=L[i]
        if v==0:
            while n>=11: k=min(n,138); out.append((18,k-11,7)); n-=k
            if n>=3: out.append((17,n-3,3)); n=0
            out+=[(0,0,0)]*n
        else:
            out.append((v,0,0)); n-=1
            while n>=3: k=min(n,6); out.append((16,k-3,2)); n-=k
            out+=[(v,0,0)]*n
        i=j
    return out
def filtra(px,h,st,bpp,usar):
    out=bytearray(); prev=bytes(st)
    for y in range(h):
        r=px[y*st:(y+1)*st]
        if not usar: out+=b'\0'+r; continue
        A=bytes(bpp)+r[:-bpp]; C=bytes(bpp)+prev[:-bpp]; best=None
        for t in (1,2,3,4):
            if t==1: q=bytes((x-a)&255 for x,a in zip(r,A))
            elif t==2: q=bytes((x-b)&255 for x,b in zip(r,prev))
            elif t==3: q=bytes((x-(a+b)//2)&255 for x,a,b in zip(r,A,prev))
            else:
                q=bytearray()
                for x,a,b,c in zip(r,A,prev,C):
                    p=a+b-c; pa,pb,pc=abs(p-a),abs(p-b),abs(p-c)
                    q.append((x-(a if pa<=pb and pa<=pc else b if pb<=pc else c))&255)
            s=sum(v if v<128 else 256-v for v in q)
            if best is None or s<best[0]: best=(s,t,q)
        out+=bytes([best[1]])+best[2]; prev=r
    return bytes(out)
def comprime(cab,raws):
    """cab: cabecera hasta filas+numero de bloques incluidos. raws: bloques ya filtrados."""
    toks=[]
    for x in raws:
        c=zlib.compressobj(9,zlib.DEFLATED,-13,9); toks.append(list(tokens_std(c.compress(x)+c.flush())))
    fl=[0]*286; fd=[0]*30
    for T in toks:
        fl[256]+=1
        for v,d in T:
            if d: assert d<=8191; fl[cod_len(v)[0]]+=1; fd[cod_dist(d)[0]]+=1
            else: fl[v]+=1
    Ll=longitudes(fl,15); Ld=longitudes(fd,15)
    while len(Ll)>257 and Ll[-1]==0: Ll.pop()
    while len(Ld)>1 and Ld[-1]==0: Ld.pop()
    R=rle(Ll)+rle(Ld); fc=[0]*19
    for s,_,_ in R: fc[s]+=1
    Lc=longitudes(fc,7); hc=19
    while hc>4 and Lc[ORDEN_CL[hc-1]]==0: hc-=1
    cl,cd,cc=codigos(Ll),codigos(Ld),codigos(Lc)
    w=W(); w.bits(len(Ll)-257,5); w.bits(len(Ld)-1,5); w.bits(hc-4,4)
    for i in ORDEN_CL[:hc]: w.bits(Lc[i],3)
    for s,e,n in R: w.huff(cc[s]); w.bits(e,n)
    w.fin()
    base=len(cab)+4*len(raws); offs=[]; cuerpo=bytearray(w.o)
    for k,T in enumerate(toks):
        while (base+len(cuerpo))%4: cuerpo.append(0)
        offs.append(base+len(cuerpo)+4)            # los desplazamientos cuentan el campo de tamano previo
        w=W(); w.bits(k==len(toks)-1,1); w.bits(2,2)
        for v,d in T:
            if d:
                s,e,n=cod_len(v); w.huff(cl[s]); w.bits(e,n); s,e,n=cod_dist(d); w.huff(cd[s]); w.bits(e,n)
            else: w.huff(cl[v])
        w.huff(cl[256]); w.fin(); cuerpo+=w.o
    ad=1
    for x in raws: ad=zlib.adler32(x,ad)
    cuerpo+=struct.pack('>I',ad)
    b=cab+struct.pack('>%dI'%len(offs),*offs)+cuerpo
    return bytes(b)                       # sin relleno; lo anade envuelve()
def imagen_nueva(orig,px):
    """orig: imagen ezip original (aporta cabecera y paleta); px: pixeles crudos nuevos"""
    h=header(orig); st=(h['w']*h['bpp']+7)//8; cab=orig[:h['data']-4*h['nb']]; raws=[]
    for k in range(h['nb']):
        r=min(h['rows'],h['h']-k*h['rows']); a=k*h['rows']
        raws.append(filtra(px[a*st:(a+r)*st],r,st,max(1,h['bpp']//8),h['bpp']==24))
    return comprime(cab,raws)
def crudo(b):
    h=header(b); ld,dd=tables(b,h['data']); st=(h['w']*h['bpp']+7)//8; px=b''
    for k,p in enumerate(h['offs']):
        r=min(h['rows'],h['h']-k*h['rows']); px+=decodifica.unfilter(inflate(b,p,ld,dd,10**7)[0],r,st,max(1,h['bpp']//8))
    return px
def zlib_verifica(b):
    """comprobacion independiente: reinserta la tabla compartida en cada bloque y lo descomprime con zlib"""
    h=header(b); fin=tablas_bits(b,h['data']*8)[2]; ini=h['data']*8; out=b''
    tab=int.from_bytes(b,'little')>>ini&((1<<(fin-ini))-1)
    for k,p in enumerate(h['offs']):
        q=(h['offs']+[len(b)])[k+1]; blk=int.from_bytes(b[p:q],'little'); n=fin-ini
        v=(blk&7|1)|tab<<3|(blk>>3)<<(3+n); d=zlib.decompressobj(-13); out+=d.decompress(v.to_bytes((q-p)+n//8+2,'little')); assert d.eof
    assert struct.pack('>I',zlib.adler32(out)) in b[-8:], 'adler'
    return out
class Esfera:
    def __init__(s,f):
        s.f=f; s.cab=bytearray(f[:0x3e0]); s.secs=[]          # (posicion de la entrada en tabla, datos)
        for base,n in ((0x1c0,4),(0x200,9),(0x290,9)):
            for i in range(n): a,z,o,l=struct.unpack_from('<4I',f,base+16*i); s.secs.append([a,base+16*i,f[o:o+l]])
        o=struct.unpack_from('<I',f,0xac)[0]; s.prev=f[o:s.off(0)]
    def off(s,k): return struct.unpack_from('<I',s.cab,s.secs[k][1]+8)[0]
    def sec(s,i): return next(x for x in s.secs if x[0]==i)
    def imagenes(s,d):
        if d[1]!=0x0c or d[2]!=0:
            c=d[1]; p=12+4*c; r=[]
            for z in struct.unpack_from('<%dI'%c,d,12): r.append(d[p:p+z]); p+=z
            return r
        return [d[12:]]
    def une(s,d,ims):
        if d[1]!=0x0c or d[2]!=0:
            c=d[1]; return d[:8]+struct.pack('<I',4*c+sum(map(len,ims)) if s.modo(d) else sum(map(len,ims)))+struct.pack('<%dI'%c,*map(len,ims))+b''.join(ims)
        return d[:8]+struct.pack('<I',len(ims[0]))+ims[0]
    def modo(s,d): return struct.unpack_from('<I',d,8)[0]==len(d)-12
    def bytes(s):
        o=0x3e0; out=bytearray(s.prev); o+=len(s.prev)
        for a,p,d in s.secs: struct.pack_into('<2I',s.cab,p+8,o,len(d)); out+=d; o+=len(d)
        return bytes(s.cab)+bytes(out)
def envuelve(im,ez):
    """im: imagen con sus 12 bytes de cabecera LVGL+tamano; ez: nuevo flujo ezip"""
    return im[:8]+struct.pack('>I',len(ez)+4)+ez+bytes(-len(ez)%4)
