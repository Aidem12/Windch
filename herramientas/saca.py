"""saca.py captura.log : escribe cada caratula que la captura vio pasar hacia el reloj (id_version.bin)."""
import sys,struct; sys.path.insert(0,'.')
from btsnoop import *
def fields(b):
    r={};p=0
    while p<len(b):
        t_=b[p];p+=1;n=0
        while 1:
            v=b[p];p+=1;n=n*128+(v&127)
            if v<128:break
        r[t_]=b[p:p+n];p+=n
    return r
d=Decoder(); buf={0:b'',1:b''}; cur=None
def fin(c):
    falta=c['n']-sum(c['v']); print(c['nom'],c['n'],'bytes, faltan',falta)
    if not falta: open('captura2/%s.bin'%c['nom'],'wb').write(c['d'])
import os; os.makedirs('captura2',exist_ok=True)
for ts,rx,k,i,p in d.run(sys.argv[1]):
    if not(k=='RFCOMM' and i[1]==4 and i[2]==0xEF and p): continue
    b=buf[rx]+p
    while len(b)>=8:
        if b[0]!=0x5a: b=b[1:]; continue
        L=b[1]*256+b[2]+5
        if len(b)<L: break
        f=b[:L]; b=b[L:]
        if f[3]!=0 or f[4]!=0x28 or rx: continue
        x=f[6:-2]
        if f[5]==2:
            g=fields(x)
            if 1 in g and 2 in g:
                if cur: fin(cur)
                n=int.from_bytes(g[2],'big'); cur=dict(nom=g[1].decode(),n=n,d=bytearray(n),v=bytearray(n)); print(t(ts),cur['nom'],n)
        elif f[5]==6 and cur:
            o=int.from_bytes(x[2:6],'big'); q=x[6:]; cur['d'][o:o+len(q)]=q; cur['v'][o:o+len(q)]=b'\1'*len(q)
    buf[rx]=b
if cur: fin(cur)
