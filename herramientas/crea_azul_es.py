"""esfera_azul.bin -> esfera_azul_es.bin: dias de la semana en espanol (SA VI JU MI MA LU DO). No envia nada."""
import math, hashlib, sys
from genera import *
from monta import monta
f=open('esfera_azul.bin','rb').read(); E=Esfera(f); W_,H_=40,266
def parte(im): return im[12:12+struct.unpack('>I',im[8:12])[0]-4]
def redondea(p,r,cerrado=False):
    """polilinea con esquinas redondeadas: p=[(x,y,redondear?)]"""
    o=[]; n=len(p)
    for i,(x,y,q) in enumerate(p):
        if not q or (not cerrado and i in(0,n-1)): o.append((x,y)); continue
        a,b=p[i-1],p[(i+1)%n]; u=[]
        for c in (a,b): d=math.dist(c[:2],(x,y)); u.append((x+(c[0]-x)*r/d,y+(c[1]-y)*r/d))
        for k in range(7): t=k/6; o.append(tuple((1-t)**2*u[0][j]+2*t*(1-t)*(x,y)[j]+t*t*u[1][j] for j in(0,1)))
    return o+[o[0]] if cerrado else o
# trazos de 12 de alto; (ancho, lista de polilineas)
G={'V':(12,[[(0,0),(6,12),(12,0)]]),'I':(0,[[(0,0),(0,12)]]),'L':(11,[[(0,0),(0,12),(11,12)]]),
   'J':(10,[redondea([(10,0,0),(10,12,1),(0,12,1),(0,8.5,0)],3)]),'U':(12,[redondea([(0,0,0),(0,12,1),(12,12,1),(12,0,0)],3)]),
   'M':(14,[redondea([(0,12,0),(0,0,1),(14,0,1),(14,12,0)],3),[(7,0),(7,10)]]),
   'A':(12,[redondea([(0,12,0),(2.2,0,1),(9.8,0,1),(12,12,0)],2.5),[(1.2,7.6),(10.8,7.6)]]),
   'D':(12,[redondea([(0,0,0),(12,0,1),(12,12,1),(0,12,0)],3.5)+[(0,0)]]),'O':(12,[redondea([(0,0,1),(12,0,1),(12,12,1),(0,12,1)],3,True)])}
def dist(px,py,a,b):
    dx,dy=b[0]-a[0],b[1]-a[1]; t=max(0,min(1,((px-a[0])*dx+(py-a[1])*dy)/(dx*dx+dy*dy or 1))); return math.hypot(px-a[0]-t*dx,py-a[1]-t*dy)
def palabra(t):
    """cobertura 0..1 en una tira de 40x20, centrada como el original"""
    an=G[t[0]][0]+G[t[1]][0]+4.6; x=20-an/2; seg=[]
    for c in t:
        for p in G[c][1]: seg+=[((a[0]+x,a[1]+3),(b[0]+x,b[1]+3)) for a,b in zip(p,p[1:])]
        x+=G[c][0]+4.6
    return [[max(0,min(1,1.65-min(dist(i+.5,j+.5,*s) for s in seg))) for i in range(W_)] for j in range(20)]
FILA={1:'VI',2:'JU',3:'MI',4:'MA',5:'LU',6:'DO'}                 # fila 0 = SA, igual en ambos idiomas
ACTIVA=[5,4,3,2,1,0,6]                                           # imagen 0=lunes ... 6=domingo
PAL={k:palabra(v) for k,v in FILA.items()}
s=E.sec(0x03000004); n=[]
for d,im in enumerate(E.imagenes(s[2])):
    b=parte(im); pal=header(b)['palette']; assert all(c[:3]==(255,255,255) or c[3]==0 for c in pal); px=bytearray(crudo(b))
    cerca=lambda a:min(range(len(pal)),key=lambda i:abs(pal[i][3]-a))
    # la fila original ocupa y=41*k+4..; se limpia y se redibuja a la misma altura
    for k in FILA:
        y0=41*k+1; tope=255 if ACTIVA[d]==k else 76
        for j in range(20):
            if y0+j>=H_: continue
            for i in range(W_): px[(y0+j)*W_+i]=cerca(PAL[k][j][i]*tope)
    n.append(envuelve(im,imagen_nueva(b,bytes(px))))
    assert crudo(parte(n[-1]))==bytes(px); zlib_verifica(parte(n[-1]))
s[2]=E.une(s[2],n)
comp=monta(E.bytes()); ip=E.imagenes(E.prev)[0]; b=parte(ip); viejo=crudo(b); nuevo=bytearray()
for i in range(390*450):
    r,g,bl=comp[4*i:4*i+3]; nuevo+=struct.pack('<H',round(r*31/255)<<11|round(g*63/255)<<5|round(bl*31/255))+viejo[3*i+2:3*i+3]
E.prev=E.une(E.prev,[envuelve(ip,imagen_nueva(b,bytes(nuevo)))])
g=E.bytes(); open('esfera_azul_es.bin','wb').write(g)
A,B=Esfera(f),Esfera(g); print('secciones cambiadas',['%08x'%a[0] for a,c in zip(A.secs,B.secs) if a[2]!=c[2]],len(f),'->',len(g),hashlib.sha256(g).hexdigest())
import decodifica as D
L=D.lienzo(1190,450,(40,40,40))
for k,(t,d) in enumerate((('1026',2),('2058',6),('0715',0))): D.pega(L,(390,450,monta(g,t,d,'80')),400*k,0)
D.png('imagenes/_azul_es.png',1190,450,bytes(L[2]))
