import colorsys, functools
from genera import *
f=open('esfera_nostalgic.bin','rb').read(); E=Esfera(f)
COLOR=(150,255,150)   # R = B a proposito: el orden RGB/BGR de la paleta no esta confirmado
@functools.lru_cache(None)
def azul(v):
    r,g,b=(v>>11)/31,((v>>5)&63)/63,(v&31)/31; h,s,l=colorsys.rgb_to_hsv(r,g,b)
    if s>0.12 and (h<0.07 or h>0.90): h=(h+0.605)%1       # solo los rojos pasan a azul
    r,g,b=colorsys.hsv_to_rgb(h,s,l); return round(r*31)<<11|round(g*63)<<5|round(b*31)
def recolorea(px):
    o=bytearray(px)
    for i in range(0,len(px),3): o[i:i+2]=struct.pack('<H',azul(px[i]|px[i+1]<<8))
    return bytes(o)
def parte(im): T=struct.unpack('>I',im[8:12])[0]-4; return im[12:12+T]
# 1) fondo
s=E.sec(0x02000001); im=E.imagenes(s[2])[0]; b=parte(im); fondo=recolorea(crudo(b)); s[2]=E.une(s[2],[envuelve(im,imagen_nueva(b,fondo))])
# 2) digitos de la hora: solo cambia el color de la paleta, la transparencia se mantiene
for i in (0x03000000,0x03000001,0x03000002,0x03000003):
    s=E.sec(i); n=[]
    for im in E.imagenes(s[2]):
        b=bytearray(parte(im)); c=header(b); 
        for k in range(len(c['palette'])):
            if b[12+4*k+3]: b[12+4*k:12+4*k+3]=bytes(COLOR)
        n.append(envuelve(im,bytes(b)))
    s[2]=E.une(s[2],n)
# 3) nombre
nom=b'Nostalgic azul'; E.cab[0x68:0x88]=nom+bytes(32-len(nom))
# 4) vista previa: se recompone y se conserva la transparencia original
from monta import monta
comp=monta(E.bytes()); ip=E.imagenes(E.prev)[0]; b=parte(ip); viejo=crudo(b); nuevo=bytearray()
for i in range(390*450):
    r,g,bl=comp[4*i:4*i+3]; nuevo+=struct.pack('<H',round(r*31/255)<<11|round(g*63/255)<<5|round(bl*31/255))+viejo[3*i+2:3*i+3]
E.prev=E.une(E.prev,[envuelve(ip,imagen_nueva(b,bytes(nuevo)))])
open('esfera_azul.bin','wb').write(E.bytes())
