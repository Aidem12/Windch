"""REAL Bluetooth (RFCOMM) connector for the sender. DISABLED on purpose.

This module is NOT run in the simulation and, as it is, refuses to send anything. It is
the point where real sending to the watch would be plugged in, a step to be taken only
with the user's explicit permission and accepting the risk (that the watch rejects the
file, restarts, or needs a reset).

To enable it you would need:
  - a Bluetooth adapter and the watch paired with this PC (not only with the phone);
  - an RFCOMM library (e.g. pybluez) installed;
  - to find the RFCOMM channel number by SDP (in the capture it was channel 2);
  - to call enviar_real(...) with confirmar=True.

While confirmar is False, any attempt raises an exception.
"""
import time
import hbt


MAC_RELOJ = '00:00:00:00:00:00'       # your watch's address
CANAL_RFCOMM = 2                       # seen by SDP/DLCI 4 in the capture


class CanalRFCOMM:
    """Thin wrapper over an RFCOMM socket. It opens nothing by itself."""

    def __init__(self, mac=MAC_RELOJ, canal=CANAL_RFCOMM):
        self.mac = mac
        self.canal = canal
        self.sock = None
        self._buf = bytearray()

    def abrir(self):
        try:
            import bluetooth            # pybluez; the simulation does not depend on it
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
    """Runs the sender against the REAL watch. Refuses unless confirmar=True."""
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
