from ezip import *
f=open('esfera_nostalgic.bin','rb').read()
for n,o,s in (('14x14',0x3636c,176),('66x16',0x3641c,432),('52x16',0x365cc,384),('fondo',0x1caf8,104564),('preview',0x3e0,116504)):
    b=f[o+0x18:o+s]; h=header(b); i={}
    try:
        ld,dd=tables(b,h['data'],i)
        print(n,{k:v for k,v in h.items() if k!='palette'},'paleta',h['palette'] and len(h['palette'])); print('   tablas',i)
        for k in range(h['nb']):
            r=min(h['rows'],h['h']-k*h['rows'])
            try:
                out,e=inflate(b,h['offs'][k],ld,dd,10**7); print('   bloque',k,'filas',r,'salida',len(out),'por fila',len(out)/r,'fin',hex(e),out[:40].hex())
            except Exception as x: print('   bloque',k,'error',x)
    except Exception as x: print(n,'error',repr(x),i)
