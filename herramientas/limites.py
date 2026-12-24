from ezip import *
from cola import imgs
import collections
def tokens(b,p,ld,dd):
    br=Bits(b,p); br.get(3); n=0
    while True:
        s=sym(br,ld)
        if s<256: yield s,0; n+=1
        elif s==256: return
        else:
            s-=257; L=LB[s]+br.get(LE[s]); k=sym(br,dd); d=DB[k]+br.get(DE[k]); assert d<=n; n+=L; yield L,d
if __name__=='__main__':
    md=ml=0; info=[]; filt=collections.Counter()
    for n,b in imgs():
        h=header(b); i={}; ld,dd=tables(b,h['data'],i); a=c=0
        for p in h['offs']:
            for L,d in tokens(b,p,ld,dd):
                if d: a=max(a,d); c=max(c,L)
        info.append((n,h['bpp'],h['nb'],h['palette'] and len(h['palette']),a,c,i['hl'],i['hd'],max(l for l,_ in ld),max(l for l,_ in dd),i['sobrantes']))
    for x in info[:8]: print(x)
    print('dist max',max(x[4] for x in info),'long max',max(x[5] for x in info),'codigo max',max(x[8] for x in info),'tablas incompletas',sum(any(x[10]) for x in info),'paletas',min(x[3] for x in info if x[3]),max(x[3] for x in info if x[3]))
    f=open('esfera_nostalgic.bin','rb').read()
    print('tras cada imagen de 8/4 bits, bpp:',collections.Counter((x[1],x[3]>16 if x[3] else None) for x in info))
    print('byte tercero de cabecera:',collections.Counter((b[0],b[2],b[3]) for _,b in imgs()))
