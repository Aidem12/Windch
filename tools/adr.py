import re,struct
b=open('sistema.bin','rb').read()
# movw/movt?
n=0
for o in range(0x337700,0x337900,2):
    h=struct.unpack_from('<H',b,o)[0]
    if h&0xfbf0==0xf2c0 or h&0xfbf0==0xf240: n+=1
print('movw/t',n)
