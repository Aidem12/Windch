import struct
f=open('esfera_nostalgic.bin','rb').read(); u=lambda o:struct.unpack_from('<I',f,o)[0]
S=[(0,0x3e0,'cabecera+tablas'),(u(0xac),None,'vista previa?')]
for base,n in ((0x1c0,4),(0x200,9),(0x290,9)):
    for i in range(n):
        a,z,o,s=struct.unpack_from('<4I',f,base+16*i); S.append((o,s,'%08x'%a))
S.sort(); S=[(o,s if s is not None else S[k+1][0]-o,n) for k,(o,s,n) in enumerate(S)]
p=0
for o,s,n in S:
    print('%06x..%06x %7d %-16s %s%s'%(o,o+s,s,n,f[o:o+28].hex(' '),'' if o==p else '  <<< HUECO/SOLAPE desde %x'%p)); p=o+s
print('fin tabla',hex(p),'fin archivo',hex(len(f)),'bytes sin explicar al final:',len(f)-p)
print('lienzo',struct.unpack_from('<HH',f,0x3dc))
print('elementos (id,x,y):',[('%08x'%u(0x320+16*i),*struct.unpack_from('<HH',f,0x32c+16*i)) for i in range(12)])
# RLE candidato: imagen pequena
o=0x3636c; print('imagen pequena completa',f[o:o+0xb0].hex(' '))
