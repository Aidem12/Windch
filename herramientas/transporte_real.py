"""Conector del Bluetooth REAL (RFCOMM) para el emisor. DESACTIVADO a proposito.

Este modulo NO se ejecuta en la simulacion y, tal cual, se niega a enviar nada. Es el
punto donde se enchufaria el envio real al reloj, un paso que solo debe darse con
permiso explicito del usuario y asumiendo el riesgo (que el reloj rechace el archivo,
se reinicie, o requiera restablecerse).

Para habilitarlo haria falta:
  - un adaptador Bluetooth y el reloj emparejado con este PC (no solo con el telefono);
  - una libreria RFCOMM (p. ej. pybluez) instalada;
  - descubrir el numero de canal RFCOMM por SDP (en la captura era el canal 2);
  - llamar a enviar_real(...) con confirmar=True.

Mientras confirmar sea False, cualquier intento lanza una excepcion.
"""
import time
import hbt


MAC_RELOJ = '00:00:00:00:00:00'       # del dispositivo del usuario; ajustar si cambia
CANAL_RFCOMM = 2                       # observado por SDP/DLCI 4 en la captura


class CanalRFCOMM:
    """Envoltorio fino sobre un socket RFCOMM. No abre nada por si solo."""

    def __init__(self, mac=MAC_RELOJ, canal=CANAL_RFCOMM):
        self.mac = mac
        self.canal = canal
        self.sock = None
        self._buf = bytearray()

    def abrir(self):
        try:
            import bluetooth            # pybluez; no es dependencia de la simulacion
        except ImportError as e:
            raise RuntimeError('falta la libreria RFCOMM (pybluez); el envio real no esta disponible') from e
        self.sock = bluetooth.BluetoothSocket(bluetooth.RFCOMM)
        self.sock.connect((self.mac, self.canal))
        self.sock.settimeout(10)

    def enviar(self, raw):
        self.sock.send(raw)

    def recibir_tramas(self, espera=5.0):
        fin = time.time() + espera
        while time.time() < fin:
            try:
                self._buf += self.sock.recv(4096)
            except Exception:
                pass
            fr, self._buf = hbt.parse(bytes(self._buf))
            self._buf = bytearray(self._buf)
            if fr:
                return fr
        return []

    def cerrar(self):
        if self.sock:
            self.sock.close(); self.sock = None


def enviar_real(face, face_id, version, confirmar=False, log=print):
    """Ejecuta el emisor contra el reloj REAL. Rehusa salvo confirmar=True."""
    if not confirmar:
        raise RuntimeError(
            'ENVIO REAL BLOQUEADO. Esto manda datos al reloj fisico. '
            'Revisa los riesgos y vuelve a llamar con confirmar=True solo si el usuario lo autoriza.')
    from emisor import Emisor
    canal = CanalRFCOMM()
    canal.abrir()
    try:
        em = Emisor(face, face_id, version, log=log)
        for raw in em.start():
            canal.enviar(raw)
        while not em.done:
            tramas = canal.recibir_tramas()
            if not tramas:
                raise TimeoutError('el reloj no respondio')
            for fr in tramas:
                for raw in em.on_frame(fr):
                    canal.enviar(raw)
        return em.ok, em.error
    finally:
        canal.cerrar()


if __name__ == '__main__':
    print(__doc__)
    print('Estado: envio real DESACTIVADO (confirmar=False por defecto).')
