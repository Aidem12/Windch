import protocolo as P
from protocolo import tlv, t
def g(m):
    try: return {a:v for a,v in tlv(m[6:-2])}
    except: return None
# LinkParams 01/01 from the watch
lp=g(next(m for _,rx,m in P.msgs if (m[4],m[5])==(1,1) and rx==1))
print('LinkParams 01/01 del reloj:')
for a,v in lp.items(): print('  tag %02x = %s'%(a,v.hex()))
t5=lp.get(5,b'')
print('\ntag 5 -> authVersion u16 =',t5[:2].hex(),'(%d)'%int.from_bytes(t5[:2],'big'),'| serverNonce(16)=',t5[2:].hex())
print('tag 7 deviceSupportType =',lp.get(7,b'?').hex(),'| tag 8 authAlgo =',lp.get(8,b'?').hex(),'| tag 9 bondState =',lp.get(9,b'?').hex(),'| tag 0c encryptMethod =',lp.get(0x0c,b'?').hex())
# which commands of service 01 appear? (auth route)
cmds=sorted({m[5] for _,rx,m in P.msgs if m[4]==1})
print('\ncomandos del servicio 01 vistos:',[hex(c) for c in cmds])
print('  presentes: 0x33(SecNeg)=',0x33 in cmds,'0x2c(PinCode)=',0x2c in cmds,'0x28(HiChain)=',0x28 in cmds,'| 0x13(Auth digest)=',0x13 in cmds,'0x0f(BondParams)=',0x0f in cmds,'0x0e(Bond)=',0x0e in cmds)
# are the messages encrypted? look for the 7c/7d/7e wrapper in any service
enc=0; total=0
for _,rx,m in P.msgs:
    total+=1; d=g(m)
    if d and 0x7c in d: enc+=1
print('\nmensajes con envoltorio de cifrado (7c):',enc,'de',total)
# see 01/16 and whether anything after 01/13 looks like a Bond
for ts,rx,m in P.msgs:
    if (m[4],m[5]) in ((1,0x16),(1,0x0e),(1,0x0f)):
        print(t(ts),'<-' if rx else '->','%02x/%02x'%(m[4],m[5]), (m[6:-2].hex() or '(vacio)'))
