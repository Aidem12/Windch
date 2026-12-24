"""Extrae todas las imagenes de la esfera a PNG y recompone la esfera. Solo lectura del .bin local."""
import os, zlib, struct
from ezip import *
f=open('esfera_nostalgic.bin','rb').read(); os.makedirs('imagenes',exist_ok=True)
def unfilter(x,h,st,bpp):
    out=bytearray(); prev=bytearray(st)
    for y in range(h):
        t=x[y*(st+1)]; r=bytearray(x[y*(st+1)+1:(y+1)*(st+1)])
        for i in range(st):
            a=r[i-bpp] if i>=bpp else 0; b=prev[i]; c=prev[i-bpp] if i>=bpp else 0
            if t==1: r[i]=(r[i]+a)&255
            elif t==2: r[i]=(r[i]+b)&255
            elif t==3: r[i]=(r[i]+(a+b)//2)&255
            elif t==4:
                p=a+b-c; pa,pb,pc=abs(p-a),abs(p-b),abs(p-c)
                r[i]=(r[i]+(a if pa<=pb and pa<=pc else b if pb<=pc else c))&255
        out+=r; prev=r
    return bytes(out)
ORDEN='<'
def rgb565a(p):
    v=struct.unpack(ORDEN+'H',p[:2])[0]; r,g,b=v>>11,(v>>5)&63,v&31
    return bytes(((r*255+15)//31,(g*255+31)//63,(b*255+15)//31,p[2]))
def decode(b):
    """b empieza en la cabecera ezip -> (w,h,RGBA)"""
    h=header(b); ld,dd=tables(b,h['data']); st=(h['w']*h['bpp']+7)//8; px=bytearray()
    for k,p in enumerate(h['offs']):
        r=min(h['rows'],h['h']-k*h['rows']); x,e=inflate(b,p,ld,dd,10**7); assert len(x)==r*(st+1)
        px+=unfilter(x,r,st,max(1,h['bpp']//8))
    rgba=bytearray()
    for y in range(h['h']):
        row=px[y*st:(y+1)*st]
        for x in range(h['w']):
            if h['bpp']==24: rgba+=rgb565a(row[3*x:3*x+3])
            else:
                n=h['bpp']; i=(row[x*n//8]>>(8-n-x*n%8))&((1<<n)-1)
                rgba+=bytes(h['palette'][i])
    return h['w'],h['h'],bytes(rgba)
def png(path,w,h,rgba):
    ch=lambda t,d: struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d))
    raw=b''.join(b'\0'+rgba[y*w*4:(y+1)*w*4] for y in range(h))
    open(path,'wb').write(b'\x89PNG\r\n\x1a\n'+ch(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))+ch(b'IDAT',zlib.compress(raw,9))+ch(b'IEND',b''))
res={}
def carga():
    secs=[('vista_previa',0x3e0,116504)]
    for base,n in ((0x1c0,4),(0x200,9)):
        for i in range(n):
            a,z,o,s=struct.unpack_from('<4I',f,base+16*i); secs.append(('%08x'%a,o,s))
    for name,o,s in secs:
        b=f[o:o+s]; cnt=b[1] if b[2]==0x0c and b[1]!=0x0c else 1
        if cnt>1:
            sizes=struct.unpack_from('<%dI'%cnt,b,12); p=12+4*cnt; ims=[]
            for z in sizes: ims.append(decode(b[p+12:p+z])); p+=z
            resto=len(b)-p
        else: ims=[decode(b[24:])]; resto=0
        res[name]=ims
        for i,(w,h,r) in enumerate(ims): png('imagenes/%s%s.png'%(name,'_%02d'%i if cnt>1 else ''),w,h,r)
        print(name,'imagenes',cnt,'tamano',{(w,h) for w,h,_ in ims},'bytes sin usar',resto)
def lienzo(w,h,c=(0,0,0)): return [w,h,bytearray(bytes(c)+b'\xff')*(w*h)]
def pega(L,im,x0,y0):
    W,H,B=L; w,h,r=im
    for y in range(h):
        for x in range(w):
            X,Y=x0+x,y0+y
            if 0<=X<W and 0<=Y<H:
                i=4*(y*w+x); j=4*(Y*W+X); a=r[i+3]
                for c in range(3): B[j+c]=(r[i+c]*a+B[j+c]*(255-a))//255
if __name__=='__main__':
    carga()
    # elementos: id, x, y
    el=[(struct.unpack_from('<I',f,0x320+16*i)[0],)+struct.unpack_from('<HH',f,0x324+16*i) for i in range(12)]
    print('elementos'); 
    for e in el: print('  %08x x=%d y=%d'%e)
    print('definiciones 07')
    for i in range(9):
        a,z,o,s=struct.unpack_from('<4I',f,0x290+16*i); print('  %08x %s'%(a,' '.join('%08x'%v for v in struct.unpack_from('<%dI'%(s//4),f,o))))
    # hoja de contacto
    todas=[im for n,v in res.items() if n not in('vista_previa','02000001') for im in v]
    L=lienzo(1100,1000,(70,70,90)); x=y=8; alto=0
    for im in todas:
        if x+im[0]+8>1100: x=8; y+=alto+8; alto=0
        pega(L,im,x,y); x+=im[0]+8; alto=max(alto,im[1])
    png('imagenes/_hoja.png',*L[:2],bytes(L[2]))
    L=lienzo(790,450); pega(L,res['vista_previa'][0],0,0); pega(L,res['02000001'][0],400,0); png('imagenes/_previa_y_fondo.png',790,450,bytes(L[2]))
