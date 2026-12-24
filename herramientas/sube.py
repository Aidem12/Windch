# sube.py DIR [NIVELES]: arbol de quien llama, por funciones (zona 1)
import sys,pickle,re,glob,bisect
T=pickle.load(open('des/calls.pkl','rb')); P=[]
for f in sorted(glob.glob('des/p*.txt')):
    for l in open(f,encoding='latin1'):
        m=re.match(r'  ([0-9A-F]{8}): push.*lr',l)
        if m: P.append(int(m[1],16))
P.sort()
F=lambda a:P[bisect.bisect_right(P,a)-1]
seen=set()
def go(a,n,d=0):
    L=T.get(a,[])
    for c in L[:12]:
        f=F(c); print('  '*d+hex(f),'(en',hex(c)+')','...' if f in seen else '')
        if f not in seen and d<n: seen.add(f); go(f,n,d+1)
go(int(sys.argv[1],0),int(sys.argv[2]) if len(sys.argv)>2 else 4)
