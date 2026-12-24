import re,struct,collections
b=open('sistema.bin','rb').read()
# start of strings in the zone 0x4a0000-0x4c8000
S=[m.start()+1 for m in re.finditer(rb'\0[\x20-\x7e]{5,}\0',b[0x4a0000:0x4c9000])]
S=set(0x4a0000+x for x in S)
P=[struct.unpack_from('<I',b,o)[0] for o in range(0,0x400000,4)]
P=[p for p in P if 0x12000000<=p<0x12c00000 ]
c=collections.Counter(P); P=list(c)
print(len(P),len(S))
best=collections.Counter()
import random
random.seed(1)
hi=[p for p in P if 0x124a0000<=p<0x12600000]
print(len(hi))
for p in random.sample(hi,min(1500,len(hi))):
    for s in S:
        best[p-s]+=1
print([(hex(k),v) for k,v in best.most_common(6)])
