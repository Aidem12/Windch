from genera import *
f=open('esfera_nostalgic.bin','rb').read(); E=Esfera(f)
print('1) contenedor reconstruido identico:',E.bytes()==f)
print('2) union de imagenes identica:',all(E.une(d,E.imagenes(d))==d for a,p,d in E.secs if a>>24 in(2,3)))
n=o1=o2=0; okz=okd=0; pads=set()
for a,p,d in E.secs+[[0,0,E.prev]]:
    if a>>24==7: continue
    for im in E.imagenes(d):
        T=struct.unpack('>I',im[8:12])[0]-4; assert (T+3)//4*4==len(im)-12 and not any(im[12+T:]); b=im[12:12+T]; assert im[4:8]==bytes(4)
        px=crudo(b); zlib_verifica(b)                       # original leido por zlib
        c=imagen_nueva(b,px); w=envuelve(im,c); assert len(w)%4==0 and w[:8]==im[:8]; n+=1; o1+=len(b); o2+=len(c)
        zlib_verifica(c); okz+=1; okd+=crudo(c)==px
print('3) imagenes',n,'originales validas con zlib; recomprimidas validas con zlib',okz,'pixeles identicos',okd,'tamano original',o1,'mio',o2)
