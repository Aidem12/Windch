# disassembles sistema.bin (Thumb-2) in parts with dumpbin; second zone: address 0x10000000 = offset 0x5502c8
import sys,struct,subprocess,os
from concurrent.futures import ThreadPoolExecutor
D=r'C:\Program Files (x86)\Microsoft Visual Studio\18\BuildTools\VC\Tools\MSVC\14.50.35717\bin\Hostx64\x64\dumpbin.exe'
b=open('sistema.bin','rb').read()[0x5502c8:]; BASE=0x10000000
def pe(o,n):
    d=b[o:o+n]; d+=b'\0'*(-len(d)%512)
    s=0x1000
    dos=b'MZ'+b'\0'*58+struct.pack('<I',64)
    coff=struct.pack('<HHIIIHH',0x1c4,1,0,0,0,0xE0,0x102)
    opt=struct.pack('<HBBIIIIII',0x10b,14,0,len(d),0,0,s,s,s)+struct.pack('<III',BASE+o-s,0x1000,512)+struct.pack('<HHHHHHI',6,2,0,0,6,2,0)+struct.pack('<IIIHHIIIIII',s+len(d)+0x1000&~0xfff,512,0,3,0,0x100000,4096,0x100000,4096,0,16)+b'\0'*128
    sec=b'.text\0\0\0'+struct.pack('<IIIIIIHHI',len(d),s,len(d),512,0,0,0,0,0x60000020)
    h=dos+b'PE\0\0'+coff+opt+sec
    return h+b'\0'*(512-len(h))+d
def one(a):
    o,n=a; f='des1/p%06x.dll'%o; open(f,'wb').write(pe(o,n))
    r=subprocess.run([D,'/nologo','/disasm:nobytes',f],capture_output=True,timeout=110)
    open('des1/p%06x.txt'%o,'wb').write(r.stdout); os.remove(f); return o,len(r.stdout),r.returncode
os.makedirs('des1',exist_ok=True)
a,z,st=[int(x,0) for x in sys.argv[1:4]]
with ThreadPoolExecutor(6) as p:
    for r in p.map(one,[(o,st) for o in range(a,z,st)]): print(hex(r[0]),r[1],r[2])
