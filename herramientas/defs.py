import sys,struct
f=open(sys.argv[1],'rb').read(); u=lambda o:struct.unpack_from('<I',f,o)[0]
v2=u(0x1c)==2; variantes=[(0xac if v2 or 1 else 0)]
def grupo(b):
    # b: donde empieza la lista de parejas (cuantos, donde) por tipo
    r=[]
    for k in range(10):
        n,o=u(b+8*k),u(b+8*k+4); r.append((n,o))
    return r
bases=[0xb0]+([0x104] if v2 else [])
for b in bases:
    g=grupo(b); print('GRUPO',hex(b),[(n,hex(o)) for n,o in g])
    for n,o in g:
        for i in range(n):
            a,p,l=(u(o+16*i),u(o+16*i+8),u(o+16*i+12))
            if a>>24 in(7,8,9): print('%08x'%a,' '.join('%08x'%u(p+q) for q in range(0,l,4)))
            if a>>24 in(2,3): 
                im=f[p:p+12]; print('%08x'%a,l,im.hex(' '),'%dx%d'%struct.unpack_from('<HH',f,p+4))
