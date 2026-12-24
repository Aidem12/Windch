from ezip import *
import ezip
f=open('esfera_nostalgic.bin','rb').read()
# arranque exacto en bits justo tras las tablas
def tab_bits(b,p):
    cap={}; orig=ezip.Bits
    class B(orig):
        def __init__(s,*a): orig.__init__(s,*a); cap['b']=s
    ezip.Bits=B; r=ezip.tables(b,p); ezip.Bits=orig; return cap['b'].p,r
for n,a,s in (('14x14',0x3636c,176),('66x16',0x3641c,432),('52x16',0x365cc,384)):
    b=f[a+0x18:a+s]; h=header(b); p,(ld,dd)=tab_bits(b,h['data'])
    br=Bits(b); br.p=p; out=bytearray(); err=None
    try:
        while True:
            q=sym(br,ld)
            if q<256: out.append(q)
            elif q==256: break
            else:
                q-=257; L=LB[q]+br.get(LE[q]); k=sym(br,dd); d=DB[k]+br.get(DE[k])
                if d>len(out): raise ValueError('dist %d>%d'%(d,len(out)))
                for _ in range(L): out.append(out[-d])
    except Exception as e: err=e
    print(n,'bit',p,'= byte %d+%d'%(p//8,p%8),'salida',len(out),'fin bit',br.p,'de',len(b)*8,'err',err)
    print(bytes(out[:80]).hex(' '))
