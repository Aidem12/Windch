# f1.py start end : shows code with literals and strings resolved
import sys,re,struct,glob,bisect
b=open('sistema.bin','rb').read()[0x5502c8:]; B=0x10000000
def w(a):
    o=a-B
    return struct.unpack_from('<I',b,o)[0] if 0<=o<len(b)-4 else None
def st(a):
    o=a-B
    if a is None or not 0<=o<len(b): return ''
    m=re.match(rb'[\x09\x0a\x20-\x7e]{3,90}',b[o:o+90]); return ' "%s"'%m.group().decode().replace('\n','|') if m else ''
def show(a,z):
    p=(a-B)//0x20000*0x20000
    for q in range(p,z-B,0x20000):
        for l in open('des1/p%06x.txt'%q,encoding='latin1'):
            m=re.match(r'  ([0-9A-F]{8}): (.*)',l)
            if not m: continue
            x=int(m[1],16)
            if x<a or x>=z: continue
            t=m[2].rstrip(); n=''
            k=re.search(r'(?<![0-9A-F])([0-9A-F]{8})\b',t)
            i=re.search(r'\[pc,#(0x[0-9A-F]+|\d+)\]',t)
            r=re.search(r'(?:add|adr|sub)\s+(\w+),pc,#(0x[0-9A-F]+|\d+)',t)
            if i and t.startswith('ldr'):
                v=w((x+4&~3)+int(i[1],0)); n=' ; =%x%s'%(v or 0,st(v))
            elif t.startswith('adr') or r:
                v=(x+4&~3)+int(r[2],0) if r else int(k[1],16) if k else None; n=' ; %x%s'%(v or 0,st(v))
            elif re.match(r'ldr\S*\s+\w+,[0-9A-F]{8}$',t):
                v=w(int(k[1],16)); n=' ; =%x%s'%(v or 0,st(v))
            print('%x: %s%s'%(x,t,n))
if __name__=='__main__': show(int(sys.argv[1],0)+(B if int(sys.argv[1],0)<B else 0),int(sys.argv[2],0)+(B if int(sys.argv[2],0)<B else 0))
