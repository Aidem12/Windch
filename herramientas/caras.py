import struct,re
b=open('sistema.bin','rb').read(); B=0x12026000
for m in re.finditer(bytes.fromhex('5aa53412'),b):
    o=m.start(); print('5AA53412 en',hex(o+B),'ctx',b[o:o+16].hex(),'antes',b[o-8:o].hex())
# formato ezipa: busca encabezados de animacion propia
for name in (b'ezipa_hdr_t',): pass
# agif/ezipa magic? busca 'eZ' o firmas cerca de .agif usage; mira tabla de recursos integrados 60030005
for pat in (b'60030005',):
    for m in re.finditer(pat,b):
        o=m.start(); print('id',hex(o+B),b[o-4:o+16].hex())
