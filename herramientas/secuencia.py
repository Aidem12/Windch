import protocolo as P
from protocolo import tlv, t
# resumen legible de toda la secuencia de la transferencia (servicios 28 y 27), con direccion
def g(m):
    try: return {a:v for a,v in tlv(m[6:-2])}
    except: return None
etq={(0x28,2):'anuncio (nombre, version, tamano)',(0x28,3):'envio del SHA-256',(0x28,4):'parametros (tam. bloque)',
     (0x28,5):'el reloj PIDE un tramo (offset, long)',(0x28,6):'datos',(0x28,7):'fin de transferencia',
     (0x27,3):'instalar/activar',(0x27,5):'resultado',(0x27,2):'estado/progreso'}
vis=set(); print('fase de transferencia:')
for ts,rx,m in P.msgs:
    key=(m[4],m[5])
    if key in etq and (key,rx) not in vis and key!=(0x28,5) and key!=(0x28,6):
        vis.add((key,rx)); d=g(m)
        extra=''
        if key==(0x28,2): extra=' tam=%s'%(d.get(2,b'').hex() if d else '?')
        print(' ',t(ts),'->' if not rx else '<-','%02x/%02x'%key,etq[key],extra)
# cuenta de peticiones de tramo y bloques
req=sum(1 for _,rx,m in P.msgs if (m[4],m[5])==(0x28,5) and rx==1)
blk=sum(1 for _,_,m in P.msgs if (m[4],m[5])==(0x28,6))
print('\npeticiones de tramo (28/05):',req,'| bloques de datos (28/06):',blk)
# el campo 02 del 28/02 = tamano
d=g(next(m for _,rx,m in P.msgs if (m[4],m[5])==(0x28,2) and not rx))
print('tamano anunciado:',int(d[2].hex(),16),'bytes  (archivo real 263696)')
