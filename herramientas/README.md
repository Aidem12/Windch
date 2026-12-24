# Herramientas

Scripts de Python (3, sin dependencias) usados para entender el reloj. Son de trabajo: muchos se escribieron para una sola comprobación y esperan archivos concretos en la carpeta actual.

**Los archivos que leen no están aquí**, porque son de HONOR o contienen datos personales: `esfera_nostalgic.bin` (una carátula de fábrica), `sistema.bin` y `ota.bin` (el sistema del reloj), `snoop/` y `captura2/` (capturas Bluetooth). Donde haga falta la dirección Bluetooth del reloj, ponla tú.

## El archivo de carátula
| Script | Qué hace |
|---|---|
| `ezip.py`, `genera.py` | Descomprimir y comprimir las imágenes en el formato del reloj, y rehacer el `.bin` |
| `decodifica.py`, `monta.py`, `compone.py` | Sacar las imágenes de una carátula y dibujarla |
| `tabla.py`, `secciones.py`, `estructura.py` | Listar las tablas de la cabecera |
| `verifica2.py` | Comprobar y dibujar un `.bin` hecho por la app con código aparte |
| `verifica_bin.py`, `valida.py`, `verifica.py` | Comprobaciones con zlib |
| `crea_b.py`, `crea_azul.py`, `crea_azul_es.py` | Las primeras carátulas, antes de la app |
| `pngs.py`, `ojos-abiertos.py` | Leer y escribir PNG; preparar las posturas del muñeco |

## El protocolo Bluetooth
| Script | Qué hace |
|---|---|
| `btsnoop.py`, `frames.py`, `protocolo.py`, `secuencia.py` | Leer una captura HCI y separar los mensajes |
| `saca.py`, `analiza.py`, `clasifica.py`, `canal.py` | Extraer las carátulas que pasaron por una captura |
| `hbt.py`, `auth.py` | Las tramas y la autenticación |
| `emisor.py`, `reloj_falso.py`, `simular.py` | El envío, contra un reloj simulado |
| `transporte_real.py` | La conexión real; desactivada a propósito |

## El sistema del reloj
| Script | Qué hace |
|---|---|
| `abre_ota.py`, `infla.py`, `mira_ota.py`, `zeros.py` | Abrir el paquete del sistema |
| `des.py`, `des1.py` | Desensamblar con `dumpbin` |
| `f.py`, `f1.py` | Mostrar código con sus textos |
| `quien.py`, `sube.py`, `xref.py`, `refs.py`, `lit.py`, `tbb.py` | Quién llama a qué, quién usa un texto, tablas de saltos |

El resto son pruebas sueltas.
