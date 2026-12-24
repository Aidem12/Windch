import sys,re,math,collections
b=open(sys.argv[1],'rb').read()
def H(x):
    c=collections.Counter(x);n=len(x);return -sum(v/n*math.log2(v/n) for v in c.values())
print(len(b)); st=65536
print(' '.join('%.1f'%H(b[i:i+st]) for i in range(0,len(b),st)))
for name,p in [('5AA53412',b'\x5a\xa5\x34\x12'),('12 34 A5 5A',b'\x12\x34\xa5\x5a'),('60030005',b'60030005'),('utterfly',b'utterfly'),('eZIP',b'eZIP'),('ezip',b'ezip'),('PK',b'PK\x03\x04'),('gzip',b'\x1f\x8b\x08'),('LVGL',b'lvgl'),('LEWIS',b'LEWIS'),('qxzhzn',b'qxzhzn'),('xz',b'\xfd7zXZ'),('lzma',b'\x5d\x00\x00')]:
    a=[m.start() for m in re.finditer(re.escape(p),b)]
    print(name,len(a),[hex(x) for x in a[:12]])
s=re.findall(rb'[\x20-\x7e]{6,}',b); print(len(s)); print([x.decode()[:80] for x in s[:80]])
