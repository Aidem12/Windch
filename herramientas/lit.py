# lit.py texto... -> direcciones de codigo que apuntan DENTRO o al inicio de cada cadena que lo contiene
import sys,struct,re
b=open('sistema.bin','rb').read(); B=0x12026000
import collections
idx=collections.defaultdict(list)
n=len(b)//4
for i,v in enumerate(struct.unpack('<%dI'%n,b[:4*n])):
    if B<=v<B+len(b): idx[v-B].append(i*4)
for a in sys.argv[1:]:
    for m in re.finditer(re.escape(a.encode()),b):
        s=m.start()
        e=b.index(b'\0',s)
        while s and 32<=b[s-1]<127 : s-=1
        for o in range(s,m.start()+1):
            if o in idx: print(a,'|',b[o:e][:70],hex(o+B),'<-',[hex(x+B) for x in idx[o]][:10])
