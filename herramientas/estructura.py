import hashlib, zlib, struct, sys; sys.path.insert(0,'.')
f=open('esfera_nostalgic.bin','rb').read(); N=len(f); u=lambda o:struct.unpack_from('<I',f,o)[0]
idh=f[0x28:0x48].decode(); print('id',idh)
# ¿es el id un MD5 de alguna parte del archivo?
cand={}
z=bytearray(f); z[0x28:0x48]=bytes(32)
starts=[0,4,0x28,0x48,0x68,0xa8,0xac,0x100,u(0xac)]
for nm,b in (('orig',f),('id a cero',bytes(z))):
    for s in starts:
        for e in (N,N-4,N-16,N-32,u(0xac)):
            if e>s: cand[(nm,hex(s),hex(e))]=hashlib.md5(b[s:e]).hexdigest()
cand['nombre']=hashlib.md5(b'Nostalgic times').hexdigest()
for x in ('801043357','801043357_qxzhzn.2.0.0'): cand[x]=hashlib.md5(x.encode()).hexdigest()
print('coincidencias MD5:',[k for k,v in cand.items() if v==idh] or 'ninguna')
print('campos 0x00..0x28',[hex(u(o)) for o in range(0,0x28,4)])
print('tabla desde 0xa8'); 
for o in range(0xa8,0x3e0,16): print('%04x'%o,' '.join('%08x'%u(p) for p in range(o,o+16,4)))
