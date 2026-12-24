import sys,struct
b=open('sistema.bin','rb').read(); B=0x12026000
tbb=int(sys.argv[1],0); n=int(sys.argv[2]); wide=len(sys.argv)>3
pc=tbb+4; o=pc-B
for i in range(n):
    if wide: e=struct.unpack_from('<H',b,o+2*i)[0]
    else: e=b[o+i]
    print(i,'->',hex(pc+2*e))
