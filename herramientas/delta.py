import struct,re,collections
b=open('sistema.bin','rb').read()
# mov.w/movw r12 + movt r12 + bx r12 -> destino
def imm(h1,h2): return ((h1&15)<<12)|((h1>>10&1)<<11)|((h2>>12&7)<<8)|(h2&255)
T=collections.Counter()
for o in range(0,0x4c0000,2):
    h=struct.unpack_from('<5H',b,o)
    if h[0]&0xfbf0==0xf240 and h[1]&0x8f00==0x0c00 and h[2]&0xfbf0==0xf2c0 and h[3]&0x8f00==0x0c00 and h[4]==0x4760:
        T[imm(h[2],h[3])<<16|imm(h[0],h[1])]+=1
print(len(T),collections.Counter(t>>16 for t in T))
H=struct.unpack('<%dH'%(len(b)//2),b)
P=bytearray(1 if (x&0xfe00==0xb400 or x==0xe92d) else 0 for x in H); n=len(P)
for pre,lo,hi in (('flash1',0x10000000,0x10100000),('ram',0x20000000,0x20100000)):
    t=[(x&~1)-lo for x in sorted(T) if lo<=x<hi and x&1]
    if len(t)<10: print(pre,len(t)); continue
    t=t[::max(1,len(t)//48)]; best=[]
    for d in range(-0x80000,len(b),4):
        s=0
        for k,x in enumerate(t):
            i=(x+d)>>1
            if 0<=i<n and P[i]: s+=1
            if k==9 and s<5: break
        else: best.append((s,d))
    best.sort(reverse=True); print(pre,len(t),[(s,hex(d)) for s,d in best[:4]])
