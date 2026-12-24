import sys,zlib,struct
b=open(sys.argv[1],'rb').read()
n=0
for w in (-15,15):
    for o in range(0x38600,0x39800):
        try:
            d=zlib.decompressobj(w); r=d.decompress(b[o:o+40000],70000)
            if len(r)>2000: print(w,hex(o),len(r),'usado',len(b[o:o+40000])-len(d.unused_data)-len(d.unconsumed_tail),d.eof,r[:24].hex()); n+=1
        except zlib.error: pass
print(n)
for i in range(0x38600,0x39000,1):
    pass
