import sys,pickle,bisect
T=pickle.load(open('des/calls.pkl','rb')); B=0x12026000
for a in sys.argv[1:]:
    a=int(a,0); a=a if a>B else a+B
    print(hex(a),'<-',[hex(x) for x in T.get(a,[])][:40])
