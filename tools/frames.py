import sys; sys.path.insert(0,'.')
from btsnoop import *
d=Decoder(); n=0
for ts,rx,k,i,p in d.run('snoop/btsnoop_hci.log'):
    if k=='RFCOMM' and i[1]==4 and i[2]==0xEF and p:
        n+=1
        # outside the transfer only lengths and headers are shown (there may be health data or notifications)
        print(n,t(ts),'<-' if rx else '->',len(p),p[:40].hex(' '),'...' if len(p)>40 else '', p[-4:].hex())
