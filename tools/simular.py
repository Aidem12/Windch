"""End-to-end test ON THE PC: sender <-> simulated watch.

It pumps frames between the two in memory. It doesn't open any Bluetooth or touch the
real watch. It serves to check that the sender speaks the protocol correctly and that
the file arrives whole and is accepted as a face.
"""
import sys
import hbt
from emisor import Emisor
from reloj_falso import RelojFalso


def correr(face, face_id='990000001', version='custom.1.0.0', verbose=True):
    log = (lambda *a: print(*a)) if verbose else (lambda *a: None)
    em = Emisor(face, face_id, version, log=log)
    rl = RelojFalso(log=log)
    # queue of pending frames: (destination, bytes)
    pend = [('reloj', f) for f in em.start()]
    n_frames = 0
    while pend and n_frames < 100000:            # drained until no frames are left
        destino, raw = pend.pop(0)
        for fr in hbt.parse(raw)[0]:
            n_frames += 1
            salida = rl.on_frame(fr) if destino == 'reloj' else em.on_frame(fr)
            otro = 'emisor' if destino == 'reloj' else 'reloj'
            pend += [(otro, s) for s in salida]
    return em, rl, n_frames


if __name__ == '__main__':
    archivo = sys.argv[1] if len(sys.argv) > 1 else 'esfera_azul.bin'
    face = open(archivo, 'rb').read()
    print('=== Simulacion de envio de %s (%d bytes) ===\n' % (archivo, len(face)))
    em, rl, n = correr(face)
    print('\n=== Resultado ===')
    print('tramas intercambiadas :', n)
    print('emisor: done=%s ok=%s error=%s' % (em.done, em.ok, em.error))
    print('reloj : done=%s ok=%s error=%s' % (rl.done, rl.ok, rl.error))
    print('archivo recibido identico al enviado:', rl.recibido == face)
    print('\nRESULTADO:', 'EXITO (en simulacion)' if (em.ok and rl.ok and rl.recibido == face)
          else 'FALLO')
