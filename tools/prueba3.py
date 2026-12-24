import zlib
from ezip import *
f=open('esfera_nostalgic.bin','rb').read()
def tabbits(b,p):
    br=Bits(b,p); 
    i={}; ld,dd=tables(b,p,i); return i,ld,dd
for n,a,s in (('14x14',0x3636c,176),('66x16',0x3641c,432),('52x16',0x365cc,384),('fondo',0x1caf8,104564),('preview',0x3e0,116504)):
    b=f[a+0x18:a+s]; h=header(b); print('\n',n,h['w'],h['h'],'offs',h['offs'],'datos',h['data'],'total',len(b))
    print('  prefijo entre tabla y bloque 0:',b[h['data']:h['offs'][0]].hex(' ')[:200])
    ends=h['offs'][1:]+[len(b)]
    for k,p in enumerate(h['offs']):
        for d in (0,):
            z=zlib.decompressobj(-15)
            try:
                x=z.decompress(b[p+d:]); r=min(h['rows'],h['h']-k*h['rows'])
                print('  zlib bloque',k,'OK',len(x),'por fila',len(x)/r,'eof',z.eof,'sobran',len(z.unused_data),'fin bloque en',len(b)-len(z.unused_data),'sig',ends[k],x[:24].hex())
            except Exception as e: print('  zlib bloque',k,d,e)
    # contiguous stream bit by bit after the tables
    br=Bits(b,h['data']); 
