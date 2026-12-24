import zlib,struct
from ezip import *
f=open('esfera_nostalgic.bin','rb').read()
def imgs():
    for n,o,s in (('previa',0x3e0,116504),('fondo',0x1caf8,104564),('14x14',0x3636c,176),('66x16',0x3641c,432),('52x16',0x365cc,384)): yield n,f[o+24:o+s]
    for base in range(9):
        a,z,o,s=struct.unpack_from('<4I',f,0x200+16*base); b=f[o:o+s]; c=b[1]; p=12+4*c
        for i,z in enumerate(struct.unpack_from('<%dI'%c,b,12)): yield '%08x_%d'%(a,i),b[p+12:p+z]; p+=z
tot=ad=0; colas={}
for n,b in imgs():
    h=header(b); ld,dd=tables(b,h['data']); raw=b''; sz=struct.unpack('>I',b'\0\0\0\0')[0]
    for k,p in enumerate(h['offs']): 
        x,e=inflate(b,p,ld,dd,10**7); raw+=x
    q=b[e:]; tot+=1; A=struct.pack('>I',zlib.adler32(raw)); C=struct.pack('>I',zlib.crc32(raw))
    k='adler32 BE' if A in q else 'adler32 LE' if A[::-1] in q else 'crc32' if C in q or C[::-1] in q else 'nada'
    colas[k]=colas.get(k,0)+1
    if tot<=6: print(n,'cola',q.hex(' '),'| adler',A.hex(' '),'crc',C.hex(' '))
print('imagenes',tot,colas)
