import sys,re
b=open(sys.argv[1],'rb').read()
# boundaries: long runs of 00/ff padding
for m in re.finditer(rb'(\x00{24,}|\xff{24,})',b): print(hex(m.start()),hex(m.end()),m.end()-m.start(),b[m.end():m.end()+24].hex())
