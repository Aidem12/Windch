import sys; sys.path.insert(0,'.')
from btsnoop import *
def tlv(b):
    out=[];p=0
    while p<len(b):
        tag=b[p];p+=1;ln=0
        while True:
            v=b[p];p+=1;ln=(ln<<7)|(v&0x7f)
            if not v&0x80: break
        out.append((tag,b[p:p+ln]));p+=ln
    return out
def pr(v):
    if all(32<=c<127 for c in v) and len(v)>1: return v.decode()
    return v.hex()
msgs=[];buf={0:b'',1:b''}
for ts,rx,k,i,p in Decoder().run('snoop/btsnoop_hci.log'):
    if k!='RFCOMM' or i[1]!=4 or i[2]!=0xEF: continue
    buf[rx]+=p
    while len(buf[rx])>=3 and buf[rx][0]==0x5a:
        L=int.from_bytes(buf[rx][1:3],'big')+5
        if len(buf[rx])<L: break
        msgs.append((ts,rx,buf[rx][:L])); buf[rx]=buf[rx][L:]
if __name__=='__main__':
    print('primeros mensajes (servicio/comando y TLV):')
    for ts,rx,m in msgs[:30]:
        body=m[6:-2]
        try: s=' '.join('%02x=%s'%(a,pr(v)) for a,v in tlv(body))
        except Exception: s=body.hex()
        print(t(ts),'<-' if rx else '->','%02x/%02x'%(m[4],m[5]),s[:150])
