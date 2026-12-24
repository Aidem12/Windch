import sys,re,zlib,struct
b=open(sys.argv[1],'rb').read()
s=[(m.start(),m.group().decode()) for m in re.finditer(rb'[\x20-\x7e]{8,}',b[:0x60000])]
import string
good=[(hex(a),t[:110]) for a,t in s if sum(c.isalpha() or c in ' _%./:' for c in t)>.85*len(t)]
print(len(good)); 
for g in good: print(*g)
