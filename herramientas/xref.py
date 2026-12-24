# llamadas (bl/b.w) a una direccion y literales que la usan
import sys,re,struct,glob
b=open('sistema.bin','rb').read(); B=0x12026000
T={}
for f in sorted(glob.glob('des/p*.txt')):
    for l in open(f,encoding='latin1'):
        m=re.match(r'  ([0-9A-F]{8}): (bl|b|b\.w|bl\.w|cbz|cbnz)\s+(?:\w+,)?([0-9A-F]{8})\s*$',l)
        if m and m[2] in('bl','b','b.w'): T.setdefault(int(m[3],16),[]).append(int(m[1],16))
import pickle; pickle.dump(T,open('des/calls.pkl','wb'))
print(len(T))
