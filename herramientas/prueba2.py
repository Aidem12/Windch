from ezip import *
f=open('esfera_nostalgic.bin','rb').read()
def syms(b,p,ld,dd,n):
    br=Bits(b,p); out=[]
    for _ in range(n):
        s=sym(br,ld)
        if s<256: out.append('%02x'%s)
        elif s==256: out.append('FIN'); break
        else:
            s-=257; L=LB[s]+br.get(LE[s]); k=sym(br,dd); out.append('<%d,%d>'%(L,DB[k]+br.get(DE[k])))
    return ' '.join(out),br.p-p*8
b=f[0x3636c+0x18:0x3636c+176]; h=header(b); ld,dd=tables(b,h['data'])
o,e=inflate(b,h['offs'][0],ld,dd,999)
for i in range(0,112,8): print(o[i:i+8].hex(' '))
print(syms(b,h['offs'][0],ld,dd,200))
for n,a,s in (('66x16',0x3641c,432),('52x16',0x365cc,384),('fondo',0x1caf8,104564),('preview',0x3e0,116504)):
    b=f[a+0x18:a+s]; h=header(b); i={}; ld,dd=tables(b,h['data'],i)
    print('\n',n,'long. total ezip',len(b))
    for k in range(h['nb']): 
        p=h['offs'][k]; print(' off',p,'bytes previos',b[p-8:p].hex(' '),'| inicio',b[p:p+12].hex(' '))
    # que arranque (en bytes) produce un bloque sin errores
    for p in range(h['offs'][0]-6,h['offs'][0]+9):
        try: x,e=inflate(b,p,ld,dd,10**6); print('  arranque',p,'OK salida',len(x),'fin',e,x[:24].hex())
        except Exception as x: print('  arranque',p,x)
