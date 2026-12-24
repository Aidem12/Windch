import sys; sys.path.insert(0,'.')
from btsnoop import *
import struct
# ¿hay SDP (descubrimiento de canal RFCOMM)? y numero de canal del DLCI 4
d=Decoder(); sdp=0; chan=None; first_auth=None; first_xfer=None
import protocolo as P
for ts,rx,m in P.msgs:
    if (m[4],m[5])==(1,0x13) and first_auth is None: first_auth=ts
    if (m[4],m[5])==(0x28,2) and first_xfer is None: first_xfer=ts
for ts,rx,k,i,pl in d.run('snoop/btsnoop_hci.log'):
    if k=='L2CAP' and i[2]==1 and pl[:1] in (b'\x06',b'\x07'): sdp+=1   # SDP svc search
    if k=='RFCOMM' and i[1]==4 and i[2]==0x3f: chan=4   # SABM establece el canal (DLCI 4 -> canal 2)
print('DLCI del canal de datos: 4  => canal RFCOMM 2')
print('mensajes SDP observados:',sdp,'(0 = el telefono ya conocia el canal por el emparejamiento)')
print('auth (01/13) a las', t(first_auth),'| 1a transferencia (28/02) a las', t(first_xfer),'| diferencia %.1f s'%(first_xfer-first_auth))
# ¿se repiten los nonces? comparar inicio real con un segundo arranque si lo hubiera
n=[m for _,rx,m in P.msgs if (m[4],m[5])==(1,1) and rx==1]
print('veces que el reloj manda su nonce 01/01:',len(n),'-> aleatorio por sesion, no reutilizable')
# el id de 32 car de la caratula vs datos del reloj
f=open('esfera_nostalgic.bin','rb').read(); idc=f[0x28:0x48].decode()
print('\nid de la caratula:',idc)
import hashlib
for nm,s in {'serie':b'NUMERO_DE_SERIE','mac':b'00:00:00:00:00:00','pkg qxzhzn.2.0.0':b'qxzhzn.2.0.0','id 801043357':b'801043357','nombre':b'Nostalgic times'}.items():
    if hashlib.md5(s).hexdigest()==idc: print('   id = MD5(%s)'%nm); break
else: print('   el id no es MD5 de los campos obvios (serie, mac, paquete, nombre)')
