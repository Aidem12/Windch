import sys, hashlib, math, collections, re; sys.path.insert(0,'.')
from btsnoop import *
sys.stdout.reconfigure(encoding='utf-8')
def crc16(b,c=0):
    for x in b:
        c^=x<<8
        for _ in range(8): c=((c<<1)^0x1021 if c&0x8000 else c<<1)&0xFFFF
    return c
def tlv(b):
    out=[];p=0
    while p<len(b):
        tag=b[p];p+=1;ln=0
        while True:
            v=b[p];p+=1;ln=ln<<7|v&0x7f
            if not v&0x80:break
        if p+ln>len(b): raise ValueError
        out.append((tag,b[p:p+ln]));p+=ln
    return out
buf={0:b'',1:b''};msgs=[]
for ts,rx,k,i,p in Decoder().run('snoop/btsnoop_hci.log'):
    if k!='RFCOMM' or i[1]!=4 or i[2]!=0xEF: continue
    buf[rx]+=p
    while len(buf[rx])>=3:
        b=buf[rx]
        if b[0]!=0x5a: buf[rx]=b[1:]; print('desincronizado',t(ts)); continue
        L=int.from_bytes(b[1:3],'big')+5
        if len(b)<L: break
        msgs.append((ts,rx,b[:L]));buf[rx]=b[L:]
ok=sum(crc16(m[:-2])==int.from_bytes(m[-2:],'big') for _,_,m in msgs)
print('mensajes',len(msgs),'CRC16 (poly 1021, ini 0) correctos',ok,'| byte 3:',collections.Counter(m[3] for *_,m in msgs))
print('servicios:',dict(collections.Counter('%02x/%02x'%(m[4],m[5]) for *_,m in msgs)))
print('\n-- control de transferencia (28) y caratula (27)')
last=None
for ts,rx,m in msgs:
    if m[4]==0x28 and m[5]!=6 or (m[4]==0x27 and m[5]!=1 and t(ts)>'05:00:0' ):
        body=m[6:-2]
        try: s=' '.join('%02x=%s'%(a,(v.decode() if len(v)>4 and all(32<=c<127 for c in v) else v.hex())[:80]) for a,v in tlv(body))
        except Exception: s=body.hex()[:120]
        if (m[4],m[5],s)!=last: print(t(ts),'<-' if rx else '->','%02x/%02x'%(m[4],m[5]),s)
        last=(m[4],m[5],s)
data=[(ts,int.from_bytes(m[8:12],'big'),m[12:-2]) for ts,rx,m in msgs if m[4]==0x28 and m[5]==6]
size=max(o+len(d) for _,o,d in data); f=bytearray(size); cov=0
for _,o,d in data: f[o:o+len(d)]=d; cov+=len(d)
f=bytes(f); open('esfera_nostalgic.bin','wb').write(f)
dt=data[-1][0]-data[0][0]
print('\nbloques',len(data),'tam.bloque',collections.Counter(len(d) for *_,d in data),'archivo',size,hex(size),'cubierto',cov,'dur %.2fs %.0f KB/s'%(dt,size/dt/1024),t(data[0][0]),t(data[-1][0]))
h=[v for ts,rx,m in msgs if m[4]==0x28 and m[5]==3 for a,v in (tlv(m[6:-2])) if len(v)==32]
print('hash enviado ',[x.hex() for x in h]); print('SHA256 local ',hashlib.sha256(f).hexdigest())
def ent(b): c=collections.Counter(b); return -sum(n/len(b)*math.log2(n/len(b)) for n in c.values())
print('entropia global %.3f'%ent(f)); print('por 16KB',' '.join('%.2f'%ent(f[i:i+16384]) for i in range(0,size,16384)))
print('cabecera\n'+'\n'.join('%06x %s'%(i,f[i:i+32].hex(' ')) for i in range(0,256,32)))
print('final\n'+'\n'.join('%06x %s'%(i,f[i:i+32].hex(' ')) for i in range(size-size%32-128,size,32)))
print('magias',{n:[hex(x.start()) for x in re.finditer(re.escape(s),f)][:4] for n,s in {'PNG':b'\x89PNG','JPG':b'\xff\xd8\xff','ZIP':b'PK\x03\x04','GZIP':b'\x1f\x8b\x08','BM':b'BM6','CERT':b'\x30\x82','PEM':b'-----'}.items()})
print('textos',[x.decode() for x in re.findall(rb'[\x20-\x7e]{7,}',f)][:40])
