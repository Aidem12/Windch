from decodifica import *
import decodifica, struct, io, contextlib
with contextlib.redirect_stdout(io.StringIO()): carga()
el=[struct.unpack_from('<IHH',f,0x320+16*i) for i in range(12)]
for e in el: print('  %08x x=%d y=%d'%e)
R=decodifica.res
defs={struct.unpack_from('<I',f,0x290+16*i)[0]:struct.unpack_from('<I',f,0x290+16*i+8)[0] for i in range(9)}
def widget(i): 
    o=defs[i]; return struct.unpack_from('<4I',f,o)
P={i:(x,y) for i,x,y in el}
# valores que muestra la vista previa: 10:08, viernes, 80 %, 328 kcal, 7645 pasos
val={0x07000003:1,0x07000004:0,0x07000005:0,0x07000006:8,0x07000007:None,0x07000008:8}
L=lienzo(390,450)
for i,x,y in el:
    if i>>24==2: pega(L,R['%08x'%i][0],x,y)
    else:
        ims=R['%08x'%widget(i)[2]]
        if i in (0x07000000,0x07000001,0x07000002): continue
        v=val[i]
        if v is None: v=4     # 0 = lunes, 4 = viernes
        pega(L,ims[v],x,y)
# numeros: bateria (izq), pasos y kcal, alineacion por determinar
def num(i,s):
    d=widget(i); ims=[R['%08x'%d[2]][int(c)] for c in s]; x,y=P[i]
    sig=struct.unpack_from('<I',f,defs[i]+16)[0]
    if sig: ims.append(R['%08x'%sig][0])            # sufijo, p. ej. '%'
    an=sum(m[0] for m in ims); al=d[0]>>24           # 0x10 derecha, 0x11 izquierda, 0x12 centrado
    x-={0x10:an,0x11:0,0x12:an//2}[al]
    for m in ims: pega(L,m,x,y); x+=m[0]
num(0x07000000,'80'); num(0x07000001,'7645'); num(0x07000002,'328')
png('imagenes/_recompuesta.png',390,450,bytes(L[2]))
A=R['vista_previa'][0][2]; B=bytes(L[2]); n=390*450
print('pixeles casi iguales a la vista previa: %.2f %%'%(100*sum(max(abs(A[4*i+c]-B[4*i+c]) for c in range(3))<=8 for i in range(n))/n))
peor=[i for i in range(n) if max(abs(A[4*i+c]-B[4*i+c]) for c in range(3))>24]
print('pixeles claramente distintos:',len(peor),'zona', (min(i%390 for i in peor),min(i//390 for i in peor),max(i%390 for i in peor),max(i//390 for i in peor)) if peor else '-')
D=lienzo(1200,450,(40,40,40)); pega(D,R['vista_previa'][0],0,0); pega(D,(390,450,B),400,0); pega(D,R['02000001'][0],800,0); png('imagenes/_comparacion.png',1200,450,bytes(D[2]))
