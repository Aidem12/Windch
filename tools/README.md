# Tools

Python scripts (3, no dependencies) used to understand the watch. They are working scripts: many were written for a single check and expect specific files in the current folder. File names, variables and printed messages are in Spanish.

**The files they read are not here**, because they belong to HONOR or contain personal data: `esfera_nostalgic.bin` (a face from the store), `sistema.bin` and `ota.bin` (the watch's system), `snoop/` and `captura2/` (Bluetooth captures). Where the watch's Bluetooth address is needed, fill in your own.

## The face file
| Script | What it does |
|---|---|
| `ezip.py`, `genera.py` | Decompress and compress pictures in the watch's format, and rebuild the `.bin` |
| `decodifica.py`, `monta.py`, `compone.py` | Extract the pictures of a face and draw it |
| `tabla.py`, `secciones.py`, `estructura.py` | List the header tables |
| `verifica2.py` | Check and draw a `.bin` made by the app, with separate code |
| `verifica_bin.py`, `valida.py`, `verifica.py` | Checks with zlib |
| `crea_b.py`, `crea_azul.py`, `crea_azul_es.py` | The first faces, before the app |
| `pngs.py`, `ojos-abiertos.py` | Read and write PNG; prepare the character's poses |

## The Bluetooth protocol
| Script | What it does |
|---|---|
| `btsnoop.py`, `frames.py`, `protocolo.py`, `secuencia.py` | Read an HCI capture and split it into messages |
| `saca.py`, `analiza.py`, `clasifica.py`, `canal.py` | Extract the faces that went through a capture |
| `hbt.py`, `auth.py` | Frames and authentication |
| `emisor.py`, `reloj_falso.py`, `simular.py` | Sending a face, against a simulated watch |
| `transporte_real.py` | The real connection; disabled on purpose |

## The watch's system
| Script | What it does |
|---|---|
| `abre_ota.py`, `infla.py`, `mira_ota.py`, `zeros.py` | Open the system package |
| `des.py`, `des1.py` | Disassemble with `dumpbin` |
| `f.py`, `f1.py` | Show code with its strings |
| `quien.py`, `sube.py`, `xref.py`, `refs.py`, `lit.py`, `tbb.py` | Who calls what, who uses a string, jump tables |

The rest are one-off tests.
