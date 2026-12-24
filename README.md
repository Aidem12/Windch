# Windch

App de Android para crear carátulas y enviarlas a un **HONOR Choice Watch 2i** ya vinculado con el teléfono, y para usar el reloj sin HONOR Health.

<p align="center"><img src="docs/pip-boy.png" width="260" alt="Carátula Pip-Boy, con el muñeco caminando"> <img src="docs/editor.png" width="225" alt="El editor de carátulas"></p>

<p align="center"><img src="docs/caratulas.png" width="520" alt="Carátulas incluidas"></p>

El instalador está en [Releases](https://github.com/Aidem12/Windch/releases/latest).

Hecha a partir de [WavesApp](https://github.com/Aidem12/WavesApp) (tema, botones y animaciones; licencia BSD, ver `LICENSE`).
Antes se llamaba «Carátulas»; por dentro sigue siendo `io.github.aidem12.caratulas`, para que se instale encima sin perder lo guardado.

> Proyecto personal, sin relación con HONOR ni con Bethesda. Solo se ha probado con un HONOR Choice Watch 2i y un Redmi Note 11 (Android 13). Úsalo bajo tu responsabilidad.

## Instalar

### Desde una PC, con cable (recomendado)

1. En el teléfono, activa las **Opciones de desarrollador** (toca siete veces el número de compilación; en Xiaomi, la versión de MIUI) y dentro de ellas la **Depuración por USB**. En Xiaomi activa también **Instalar vía USB**.
2. En la PC, descarga [Platform-Tools de Android](https://developer.android.com/tools/releases/platform-tools), que trae `adb`.
3. Conecta el teléfono, acepta el aviso de depuración y, en la carpeta donde está el APK, ejecuta:

   ```
   adb install -r Windch.apk
   ```

4. En Xiaomi aparece un aviso en el teléfono que dura unos 10 segundos: acéptalo.

`-r` actualiza la app sin borrar lo que tengas guardado. Si `adb` no se reconoce, usa la ruta completa a `adb`; si no aparece el teléfono, compruébalo con `adb devices`.

### Abriendo el APK en el teléfono

Play Protect puede bloquear `Windch.apk` si se abre directo en el teléfono. La app pide leer las notificaciones, para pasarlas al reloj y saber qué canción suena, y Play Protect desconfía de ese permiso en las apps que no vienen de una tienda. No hace falta desactivar Play Protect: instálala con el comando de arriba.

Si el teléfono no la bloquea, Android pedirá permitir que el navegador o el gestor de archivos instale apps.

### Después de instalar

- Si Android 13 o posterior dice **«Ajuste restringido»** al dar el permiso de notificaciones, abre la información de la app, toca ⋮ y elige «Permitir ajustes restringidos».
- El reloj habla con una sola app a la vez. Si HONOR Health tiene ocupada la conexión, ciérrala con «Forzar detención»; la app lleva a esa pantalla.
- Para el clima, elige tu ciudad en **Reloj › Tiempo**.

## Qué hace

- **Galería**: las carátulas guardadas en el teléfono, dibujadas como se verán en el reloj.
- **Editor**: toca una parte para elegirla, arrástrala para moverla y pellizca para cambiar su tamaño. Fondo con foto, color, degradado o dibujo;
  hora en números, con manecillas (8 estilos, con o sin segundero) o las dos; día en español, fecha, segundos, AM/PM, temperatura con el icono del tiempo, batería, pasos
  (también en anillo según la meta), calorías, distancia, pulso, oxígeno y estrés. La hora tiene tamaño, ancho y largo por separado; cada dato, sus propios números. Lo que se edita se guarda solo.
- **Pip-Boy** (`Vault.kt`, fondo `Vault`): las pestañas y el muñeco que camina no se mueven; cada dato es una parte normal del editor, que se arrastra. Su color cambia todo a la vez.
  Para ella, cualquier dato puede llevar un texto antes y después del número («STIMPAK (76)»), un icono más grande, y la temperatura un sol de 7:00 a 18:59 y una luna el resto. En formato de 12 horas `0x1108` da 9 tanto a las 9:00 como a las 21:00: por eso el dibujo lleva los dos en líneas alternas y AM/PM (`0x1310`) tapa el que no toca (**sin confirmar con el reloj real**).
  El muñeco da hasta dos pasos por segundo con las 8 posturas, así que da la vuelta en 4 s; con `STEPS = 4` en `Vault.kt` usa `1`, `3`, `5` y `7.png` y tarda 2 s, con saltos mayores. Los ojos van siempre abiertos: en `4`, `5` y `6.png` son los de `3.png`. RADAWAY es el porcentaje de la meta de calorías (`0x2310`), que siempre tiene valor; el estrés no. El reloj cuenta los segundos dos veces (`0x1118`, la hora, y `0x1138`, su contador propio) y cambian en momentos distintos: la mitad de las imágenes va con el contador y la otra mitad, encima, con la hora. Desde la 0.6.5 el muñeco es liso, sin líneas: donde los dos pasos de un segundo coinciden, la de encima tapa; donde no, deja ver la de atrás (`Vault.men`; un 5 % como mucho de los puntos no puede acertar en todos los pasos y copia a sus vecinos). El ritmo entre los dos pasos cambia cada vez que se enciende la pantalla (`service_reset_time`); no se puede elegir. Método confirmado en el reloj el 2026-12-23 con una carátula de prueba; ver [la investigación](docs/INVESTIGACION.md). El porcentaje de la meta de pasos (`0x2110`) como número sí funciona en el reloj.
- **Profundidad**: la hora puede ir detrás de lo que hay en primer plano. Se distingue con el reconocedor de Google (dentro del teléfono), por luz o pintándolo.
  No cambia el formato del reloj: a cada una de las 40 cifras se le recorta lo que queda tapado en su sitio.
- **En el reloj**: las carátulas que tiene dentro, para poner otra o borrar una descargada. No borra las de fábrica ni la que está puesta.
- **Salud**: pasos, distancia, calorías, pulso, oxígeno, sueño y deportes que cuenta el reloj, guardados solo en este teléfono.
- **Reloj**: buscar el reloj (01/46 `{01:01}` suena, `{01:00}` para; el reloj avisa con 01/45 si alguien lo para), mediciones automáticas (pulso, oxígeno, sueño y estrés, que el reloj llama «presión»: 20/09 con estado 1 activado, 2 apagado), alarmas, contactos, tiempo, música, buscar el teléfono, meta y datos personales.
- **Deporte al aire libre**: el reloj no tiene GPS; pide la posición con 18/02, dice qué entiende con 18/01 y la app se la manda cada segundo con 18/03 (`Gps.kt`). Las coordenadas van con el último byte primero, al revés que el resto. Formato leído en Gadgetbridge; **sin confirmar todavía con el reloj real**.
- **Alertas** (en Salud, `Guard.kt`): aprende el pulso en reposo de los últimos 14 días (mínimo 3 días y 200 minutos sin pasos) y avisa si se sale varios minutos seguidos, o si hay dos medidas de oxígeno por debajo de 90 %. Además pone los límites en el propio reloj (07/1d pulso alto, 07/22 bajo, 07/25 oxígeno). No es un aparato médico.
- **Música**: 25/02 lleva el estado con los números de Android (3 suena, 2 pausa). La canción necesita el permiso de notificaciones.
- **Avisos**: manda al reloj las notificaciones de las apps elegidas y las llamadas de WhatsApp y similares. Las del teléfono suenan por el perfil manos libres de Android.
- **Envío**: por Bluetooth. Cada envío ocupa el sitio de la anterior carátula hecha aquí
  (`801043357`) y no toca las demás.

El reloj guarda 5 carátulas descargadas; con esas ya no admite otra nueva (responde `000222e9`, lo mismo que cuando la que se cambia está en uso).

El reloj habla con una sola app a la vez: con «Mantener la conexión» activado, HONOR Health no sincroniza, y lo que recoge una app no lo recibe la otra.

HONOR Health suele tener ocupada la conexión con el reloj. Para enviar hay que cerrarla con «Forzar detención»; la app lleva a esa pantalla.

Internet se usa para el tiempo de la ciudad elegida (Open-Meteo); el reconocedor de fotos de Google puede mandar sus estadísticas. Los datos de salud y del reloj no salen del teléfono.

Sin resolver: el formato en que el reloj entrega su historial de estrés (se escribe en el registro).

## Compilar

`bash construir.sh` copia el proyecto a una carpeta de ruta corta (`CARATULAS_BUILD`, o `%LOCALAPPDATA%\Temp\caratulas-build`) y compila allí.
Las pruebas: `bash construir.sh :app:testCompletaDebugUnitTest`.

Hacen falta Windows con Git Bash, JDK 17 y el SDK de Android. Los APK van firmados con la clave de pruebas de cada PC: uno compilado en otra no se instala encima del de Releases.

El tipo `ensayo` (`:app:assembleCompletaEnsayo`) es tan rápido como `release` y añade las herramientas de `src/debug` para probar con el reloj real por ADB.

## Archivos

| Archivo | Qué hace |
|---|---|
| `Ezip.kt` | Comprime las imágenes en el formato del reloj y las vuelve a leer para comprobarlas |
| `FaceFile.kt` | Arma el `.bin` con cualquier lista de elementos (tope propio: 330 KB más las manecillas); si pesa demasiado, baja la calidad del fondo. De `assets/plantilla.bin` solo usa el principio de la cabecera y las esquinas |
| `Pieces.kt` | Las manecillas y los iconos del tiempo (todos de un solo color, el de la carátula) |
| `Vault.kt` | El fondo Pip-Boy: lo que no cambia, los pasos del muñeco (`assets/fotos/pip`), el sol y la luna |
| `Gif.kt` | Lee un GIF; todavía no lo usa ninguna pantalla |
| `Gps.kt` | La posición del teléfono para los ejercicios |
| `Painter.kt` | Dibuja cada pieza; la vista previa usa estas mismas piezas |
| `WatchLink.kt` / `Watch.kt` | La conversación con el reloj / la conexión Bluetooth y sus errores |
| `Patterns.kt` | Los fondos dibujados y lo que va delante de la hora |
| `Depth.kt`, `Subject.kt` | La hora detrás de la imagen: controles y reconocimiento |
| `Setup.kt`, `Remote.kt`, `Weather.kt`, `Workout.kt` | Ajustes del reloj, música y teléfono perdido, tiempo, deportes |
| `Numerals.kt` | Los números dibujados por la app |
| `Live.kt`, `Health.kt`, `Notices.kt` | La conexión permanente, los datos de salud y los avisos |
| `Editor.kt`, `Gallery.kt`, `FaceScreen.kt`, `ShelfScreen.kt`, `HealthScreen.kt`, `WatchScreen.kt`, `NoticeScreen.kt` | Las pantallas |

## Formato de la carátula

Cabecera hasta `0xb0`; diez parejas (cuántos, dónde) por tipo: 0 elementos, 2 imágenes sueltas, 3 conjuntos de imágenes, 4 animaciones, 7 reglas (vistos en otros relojes con el mismo tipo de archivo, `5AA53412`: 5 programas Lua, 8 partes que se pueden elegir, 9 zonas que se tocan). Cada entrada: `id, 0, dónde, tamaño`.
Una regla dice qué dato se muestra (`Source` en `FaceFile.kt`), con qué imágenes y cómo. Las manecillas son de 40 × 390, sin comprimir (RGB565 y opacidad), y giran sobre (20, 195). El giro se puede multiplicar (28800 décimas de grado por minuto = 8 vueltas, probado el 2026-12-23 sin reinicio), pero el segundero avanza a saltos: uno por segundo, de 48° en ese caso. Lo que depende de los segundos no cambia más rápido que eso. El dato `0x1120` (¿milisegundos?) se queda en 0 en este reloj: no sirve para animar (el sistema pide la hora sin milisegundos; detalles en [la investigación](docs/INVESTIGACION.md)).
Una animación son 12 bytes: conjunto de imágenes (4), cuántas (2), milisegundos por imagen (2), veces (2) y dos ceros. Leído en [openmemeband](https://github.com/TouchTechClub/openmemeband) y [band10-toolkit](https://github.com/utsabfdahal/band10-toolkit), de una Xiaomi Band 10; **en este reloj no sirve de momento**: con veces = 0 y con 0xFFFF (una bolita sola, sin nada más, 2026-12-23) acepta la carátula y no se reinicia, pero la imagen se queda quieta. Butterfly, que sí se mueve, es la de fábrica `60030005`: está programada dentro del sistema, no es un archivo de carátula. **No usarla**: las tres veces que se envió otra carátula mientras estaba puesta una con esta tabla, el reloj cortó la conexión a mitad del envío (al menos una vez se reinició y volvió a una de fábrica); reemplazando carátulas sin ella no ha pasado. También se reinició al poner una de fábrica desde la app: falla cuando una así deja la pantalla, pero tras el reinicio queda puesta la nueva. Por eso la prueba de seis muñecos (veces 0xFFFF y 20, datos `0x1119` y `0x1120`) no llegó a verse: esos datos siguen sin probar. Antes de reemplazar una así, poner otra en el reloj.
Un texto detrás de un número se centra en vertical con las cifras: las dos imágenes han de medir lo mismo de alto.
`herramientas/verifica2.py archivo.bin vista.png` lo lee y lo dibuja con código aparte.

## Documentación y herramientas

- [`docs/INVESTIGACION.md`](docs/INVESTIGACION.md): lo averiguado sobre el sistema del reloj y las animaciones.
- [`herramientas/`](herramientas/README.md): los scripts de Python usados para entender el protocolo, el archivo de carátula y el sistema.

## Créditos

- El protocolo Honor/Huawei Link y la constante de la autenticación se conocen gracias a [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) (AGPL).
- El formato de carátula `5AA53412`, con ayuda de [openmemeband](https://github.com/TouchTechClub/openmemeband) y [band10-toolkit](https://github.com/utsabfdahal/band10-toolkit).
- Tiempo: [Open-Meteo](https://open-meteo.com/).
- Vault Boy y Pip-Boy pertenecen a Bethesda; las imágenes de esa carátula no están cubiertas por la licencia de este proyecto.
