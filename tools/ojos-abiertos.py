# Gives poses 4, 5 and 6 the open eyes of pose 3, lining up the head. It only copies points from the existing frames.
import sys; from pngs import *
src,out=sys.argv[1:3]; I=[lee(f'{src}/{i}.png') for i in range(8)]; w,h=I[0][:2]
A=[bytearray(p[2][3::4]) for p in I]
at=lambda a,x,y: a[y*w+x] if 0<=x<w and 0<=y<h else 0
R=3; eyes=[(35,37,44,51),(57,37,66,51)]   # boxes of the eyes in pose 3 (x0,y0,x1,y1)
inside=lambda x,y: any(a-2<=x<c+2 and b-2<=y<d+3 for a,b,c,d in eyes)
pts=[(x,y) for y in range(26,74) for x in range(32,74) if not inside(x,y)]
for n in range(8):
    best=min((sum(abs(at(A[R],x,y)-at(A[n],x+dx,y+dy)) for x,y in pts),dx,dy) for dx in range(-8,9) for dy in range(-10,11))
    if n in (4,5,6):
        _,dx,dy=best
        for a,b,c,d in [(32,38,44,52),(53,38,67,52)]:   # the area of each eye, with no remains of the eyelid
            for y in range(b,d):
                for x in range(a,c): A[n][(y+dy)*w+x+dx]=255
        for a,b,c,d in eyes:
            for y in range(b,d):
                for x in range(a,c): A[n][(y+dy)*w+x+dx]=at(A[R],x,y)
        p=bytearray(I[n][2]); p[3::4]=A[n]; escribe(f'{out}/{n}.png',w,h,bytes(p))
    print(n,best)
