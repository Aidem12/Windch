from ezip import *
import collections
f=open('esfera_nostalgic.bin','rb').read()
for n,a,s in (('14x14',0x3636c,176),('66x16',0x3641c,432),('52x16',0x365cc,384),('fondo',0x1caf8,104564),('preview',0x3e0,116504)):
    b=f[a+0x18:a+s]; h=header(b); ld,dd=tables(b,h['data']); print(n,h['w'],'x',h['h'],'bpp',h['bpp'])
    for k,p in enumerate(h['offs']):
        r=min(h['rows'],h['h']-k*h['rows'])
        try:
            x,e=inflate(b,p,ld,dd,10**7); st=len(x)//r
            print('  bloque',k,'filas',r,'salida',len(x),'por fila',len(x)/r,'fin',e,'siguiente',(h['offs']+[len(b)])[k+1],'filtros',dict(collections.Counter(x[::st])))
        except Exception as x: print('  bloque',k,'error',repr(x))
