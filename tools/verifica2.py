"""Reads a .bin made by the app with separate code (Python), checks its whole structure and draws it. Usage: verifica2.py x.bin [preview.png]"""
import sys,os,struct,math
A=[os.path.abspath(p) for p in sys.argv[1:]]
os.chdir(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0,'.')
from genera import zlib_verifica
import decodifica as D
MUESTRA={0x1108:10,0x110a:1,0x1109:0,0x1110:26,0x1112:2,0x1111:6,0x1118:36,0x1119:6,0x1210:12,0x1218:23,0x1220:2,0x1310:0,0x2108:7645,0x2110:76,0x2118:366,0x2208:72,0x2308:328,0x2508:98,0x2608:34,0x3120:24,0x3130:13,0x4108:80}
def lee(f):
    u=lambda o:struct.unpack_from('<I',f,o)[0]
    assert f[:4]==bytes.fromhex('5aa53412') and u(0x1c)==1
    tam=u(0x20); assert u(0xac)==tam
    tablas={}; p=0x100
    for t in range(10):
        n,o=u(0xb0+8*t),u(0xb4+8*t); assert o==p,(t,hex(o),hex(p)); assert n==0 or t in(0,2,3,4,7); p+=16*n
        tablas[t]=[[u(o+16*i+4*k) for k in range(4)] for i in range(n)]
    n=len(tablas[0]); assert 1<=n<=24 and p+16*n==tam,('cabecera',n)
    el=[]
    for i,(a,z,o,l) in enumerate(tablas[0]):
        assert (a,z,o,l)==(i,0,p+16*i,16); q=u(o+4); assert u(o+8)==u(o+12)==0; el.append((u(o),q&0xffff,q>>16))
    usados=0
    def seccion(o,l):
        nonlocal usados
        b=f[o:o+l]
        if b[:4]==b'\x04\0\0\0':
            assert l==46820 and b[4:20]==bytes.fromhex('28008601d8b600000100000000000000'); r=b''.join(D.rgb565a(b[20+3*i:23+3*i]) for i in range(15600)); return [(40,390,r)]
        assert b[0]==0x28 and b[2:4]==(b'\x0c\0') or b[:4]==bytes.fromhex('280c0000'); uno=b[2]==0; w,h,s=struct.unpack_from('<HHI',b,4)
        zs=[l-12] if uno else list(struct.unpack_from('<%dI'%b[1],b,12)); q=12 if uno else 12+4*b[1]; assert sum(zs)==s and q+s==l
        r=[]
        for z in zs:
            im=b[q:q+z]; k=struct.unpack('>I',im[8:12])[0]; assert len(im)==12+k-4+(-(k-4)%4); zlib_verifica(im[12:12+k-4]); v=struct.unpack('<I',im[:4])[0]
            assert (v>>10&0x7ff,v>>21)==(w,h)==struct.unpack('>HH',im[16:20]); r.append(D.decode(im[12:])); q+=z
        return r
    fin=tam+0; l0=min(e[2] for t in(2,3,4,7) for e in tablas[t])-tam
    previa=seccion(tam,l0)[0]; fin=tam+l0; ims={}; reglas={}; anim={}
    for t in(2,3,4,7):
        for i,(a,z,o,l) in enumerate(tablas[t]):
            assert z==0 and o==fin and o%4==0 and a==(t<<24)+i+(t==2); fin+=l
            if t==4:
                s,n,ms,v,z=struct.unpack_from('<I4H',f,o); assert l==12 and z==0 and len(ims[s])==n and ms>0; anim[a]=(s,n,ms,v); print('  animacion %08x: %d imagenes, %d ms, veces %d'%(a,n,ms,v))
            elif t==7: reglas[a]=struct.unpack_from('<%dI'%(l//4),f,o)
            else: ims[a]=seccion(o,l)
    assert fin==len(f)
    citados={e[0] for e in el if e[0]>>24==2}|{x[0] for x in anim.values()}; assert {e[0] for e in el if e[0]>>24==4}==set(anim); ims.update({a:ims[x[0]] for a,x in anim.items()})
    for a,r in reglas.items(): citados|={x for x in ((r[2],) if len(r)>8 else r[2:5]) if x>>24 in(2,3)}
    assert citados=={a for a in ims if a>>24!=4},('sin usar',[hex(x) for x in citados^{a for a in ims if a>>24!=4}]); assert {e[0] for e in el if e[0]>>24==7}==set(reglas)
    return el,ims,reglas,previa
def gira(L,im,x0,y0,ang):
    W,H,B=L; w,h,r=im; c,s=math.cos(ang),math.sin(ang); cx,cy=x0+20,y0+195
    for Y in range(H):
        for X in range(W):
            dx,dy=X-cx,Y-cy; x=int(dx*c+dy*s+20.5); y=int(-dx*s+dy*c+195.5)
            if 0<=x<w and 0<=y<h:
                i=4*(y*w+x); a=r[i+3]
                if a:
                    j=4*(Y*W+X)
                    for k in range(3): B[j+k]=(r[i+k]*a+B[j+k]*(255-a))//255
def pinta(el,ims,reglas,m=MUESTRA):
    L=D.lienzo(390,450)
    for a,x,y in el:
        if a in ims: D.pega(L,ims[a][0],x,y); continue
        r=reglas[a]; cc=r[0]>>24; n=r[0]>>16&255; src=r[0]&0xffff; v=m[src]
        if cc==0x30: k=v+(m[0x1110]/60 if src==0x1108 else 0); gira(L,ims[r[2]][0],x,y,math.radians(k/(r[4]>>8)*(r[6]>>16)/10)); continue
        s=ims[r[2]]
        if cc==0x20: D.pega(L,s[max(i for i,q in enumerate(r[4:]) if v>=q) if len(r)>4 else v],x,y); continue
        t='%d.%02d'%(v//100,v%100) if cc&8 else str(v).rjust(n,'0') if cc&4 else str(v); al=cc&3
        g=[(c,s[10 if c=='-' else 11 if c=='.' else int(c)]) for c in t]+([(' ',ims[r[4]][0])] if r[4] else []); pt=r[3]-256 if r[3] else 0
        w=sum(i[0] for _,i in g)+pt; x-={0:w,1:0,2:w//2}[al]
        for c,i in g: x+=pt if c=='.' else 0; D.pega(L,i,x,y); x+=i[0]
    return L
if __name__=='__main__':
    f=open(A[0],'rb').read(); el,ims,reglas,previa=lee(f); print(os.path.basename(A[0]),len(f),'elementos',len(el),'imagenes',sum(map(len,ims.values())),'bien')
    if len(A)>1:
        L=pinta(el,ims,reglas); B=D.lienzo(790,450,(40,40,40)); D.pega(B,(390,450,bytes(L[2])),0,0); D.pega(B,previa,400,0); D.png(A[1],790,450,bytes(B[2]))
