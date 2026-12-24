import sys,struct,re
b=open('sistema.bin','rb').read(); B=0x12026000
for a in sys.argv[1:]:
    s=a.encode()
    for m in re.finditer(re.escape(s)+b'\0',b):
        o=m.start()
        while o and b[o-1]>=0x20 and b[o-1]<0x7f: o-=1
        r=[hex(x.start()) for x in re.finditer(re.escape(struct.pack('<I',B+o)),b)]
        print(a,hex(o),'<-',r[:12])
