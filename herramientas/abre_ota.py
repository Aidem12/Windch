import sys,zlib,struct,re
b=open(sys.argv[1],'rb').read()
p=b.find(bytes.fromhex('00406a0000280000'))+16
out=bytearray(); n=0
while p<len(b) and len(out)<0x6a4000:
    d=zlib.decompressobj(-15)
    try: r=d.decompress(b[p:p+30000])
    except zlib.error as e: print('error',hex(p),e,len(out)); break
    used=min(30000,len(b)-p)-len(d.unused_data)
    if n<6: print(hex(p),used,len(r),d.eof,b[p-8:p].hex(),b[p+used:p+used+16].hex())
    out+=r; n+=1
    if not d.eof: print('sin fin',hex(p),len(r)); break
    q=p+used
    # siguiente cabecera: probar pocos desplazamientos
    for k in range(0,24):
        try:
            e=zlib.decompressobj(-15); t=e.decompress(b[q+k:q+k+30000])
            if len(t)==10240 and e.eof or len(t)==10240: break
        except zlib.error: pass
    else: print('no hay siguiente',hex(q),b[q:q+48].hex(),len(out)); break
    p=q+k
print('bloques',n,'abierto',len(out),hex(p),hex(len(b)))
open(sys.argv[2],'wb').write(out)
