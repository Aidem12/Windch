# Investigación del sistema del reloj HONOR Choice Watch 2i

Objetivo: que el muñeco del Pip-Boy camine más fluido (más de un cambio por segundo),
como la carátula de fábrica Butterfly (`60030005`).

Marcas: **[código]** leído en el sistema · **[reloj]** visto en el reloj · **[suposición]** sin comprobar.

> Revisado el 2026-12-23. La primera versión tenía errores; ver «Correcciones» al final.

## Archivos
Estos archivos **no están en el repositorio**: son de HONOR. Hay que sacarlos de un reloj o teléfono propio.

- `ota.bin`: copia de `LEWIS-WB00_1.1.0.43_OTA.apk` (sistema del reloj). Solo se lee; no se instala ni se envía.
- `sistema.bin`: abierto. 5 826 560 de 6 963 200 bytes; el archivo del teléfono viene cortado al final,
  así que falta una parte por ver.
- Bloques de 10 KB en deflate crudo desde 0x389b6 del ota: `[tamaño comprimido u32][0x2800 u32][datos]`.
- `des/`: desensamblado, dirección = 0x12026000 + desplazamiento.
- `des1/`: segunda zona, dirección 0x10000000 = desplazamiento 0x5502c8.
- `textos.txt`: cadenas con su desplazamiento.

## Scripts (carpeta `herramientas`)
- `f.py INI FIN` / `f1.py INI FIN`: código con textos resueltos (zona 1 / zona 2).
- `quien.py DIR`: quién llama. `lit.py TEXTO`: quién usa un texto.
- `tbb.py DIR N`: tabla de saltos.
- OJO en Git Bash: `export MSYS2_ARG_CONV_EXCL='*'` antes de buscar textos que empiecen por `/`;
  si no, los convierte en rutas de Windows y «no encuentra» nada.

## Butterfly
- [código] Las seis de fábrica están en una tabla fija en 0x12575f54 (28 bytes cada una: nombre, `60030001`…`60030006`,
  puntero a sus funciones). Butterfly es **código nativo compilado dentro del sistema**. No es un archivo ni JavaScript.
- [suposición] Que use el reproductor ezipa/agif: el sistema lo tiene, pero no se ha seguido hasta Butterfly.

## ¿Puede nuestra carátula ser una app interna? No por el camino normal
- [código] El sistema trae un motor JavaScript (QuickJS) y al arrancar busca carátulas en `/dynamic_app/qjs_wf/`
  y `/built_in_app/qjs_wf/` (0x12258824: `NOMBRE/NOMBRE_main.js` + `_thumb.bin`).
- [código] Pero en el código visto solo se montan `/dev` y un disco en memoria RAM en `/` (0x1231df22). `mountfs` para una memoria
  permanente existe solo como orden de consola. Parece herencia del kit del fabricante del chip, sin uso.
- [código] Lo que llega por Bluetooth no va a carpetas: `WearSdkFileOpen` (0x121cabcc) compara el nombre con
  13 casillas fijas (`/watchface/`, `/album_watchface/`, `firmware.bin`…) y escribe en zonas fijas de la memoria.
  Otro nombre → «unknown file».
- Quedaría modificar e instalar el sistema del reloj: puede inutilizarlo. NO hacer.

## Motor de carátulas enviadas (`5AA53412`)
- Lector de tablas 0x1235daf8. Tablas 5 y 6 se ignoran.
- **Tabla 4 (animación): NO USAR.** [código] Reserva 12 bytes y copia 16 (corrompe memoria → reinicio). Su creador
  0x1235c964 sí pone una tarea con intervalo, pero sin función de dato, así que no avanza. [reloj] quieta + reinicio.
- Reglas (tabla 7), creador 0x1235c180. +0 fuente, +3 clase, +6 intervalo (`ANY` en `FaceFile.kt` = 1000), +8 imagen.
- Intervalo en clases 1–3 con fuente de hora: 1–99 se respeta; 0 o ≥100 pasa a 100 ms. Es decir, ya se miraba
  10 veces por segundo; bajarlo no ayuda porque el dato no cambia antes.
- `Choice` sin pasos: [código] imagen = valor módulo número de imágenes (0x12299452), así que da la vuelta solo.
- Dato de todas las clases: `clock_data_refresh` 0x1221f408.

## Milisegundos: existen, pero no llegan
- [código] La función de hora (0x121d7d6c → 0x10026a10) con 1 calcula milisegundos; con 0 los pone a cero.
  `clock_data_refresh` la llama con **0** (0x1221f462). Por eso 0x1120–0x1123 dan 0 [reloj: 0x1120 = 0].
- Lo mismo afecta a las manecillas: `segundos + ms/1000` con ms = 0 → saltan de segundo en segundo, sea
  cual sea el intervalo. El «modo 4» NO es suave: es el que redondea. No merece prueba.

## Vía abierta: dos relojes a destiempo → hasta 2 cambios por segundo
- [código] Fuente **0x1138**: contador del sistema en ms / 1000 (0x1221f9da → 0x100269f8). No sale del mismo sitio que
  los segundos (0x1118, reloj de tiempo real). Se pone en hora en `service_reset_time` (0x10027a34) con segundos enteros.
- [suposición] Si ambos cambian en momentos distintos del segundo, dos `Choice` superpuestos dan 2 cambios/s.
  Si al ponerse en hora quedan alineados, no se gana nada. El desfase no se puede elegir y puede variar
  al reiniciar o sincronizar.
- Los dos se ponen en hora con el mismo segundo entero, así que la hora (s) cambia primero y el contador (u) un rato
  después con el mismo número: (s=j, u=j-1) → (s=j, u=j). Sirve un ciclo de 4 (divide a 60 y a 86400).
- **Entrelazado (8 posturas):** abajo `Choice(0x1138)` con 4 imágenes, cada una con dos posturas en líneas pares e impares;
  arriba `Choice(0x1118)` con 2 persianas de líneas negras. Postura visible = 2j si solo cambió s, 2j+1 cuando cambia u.
- [reloj] **FUNCIONA** (prueba enviada el 2026-12-23 23:19, sin reinicio): se ve al muñeco caminar de forma continua.
  A (segundos) va casi siempre 1 por delante de B (0x1138); una vez se vieron iguales.
- [código] **Por qué cambia el desfase:** al encender la pantalla (`resume_app_when_awake`, 0x121e54fe) se llama a
  `service_reset_time`, que pone B = hora leída, con ms = 0. B cambia entonces N segundos exactos después del encendido, y A
  cuando toca en el reloj de tiempo real. El desfase es la fracción de segundo en que se encendió: distinto cada vez
  y NO se puede elegir desde una carátula ni con la hora que manda la app. Las dos posturas de cada segundo duran f y 1-f; en el
  peor caso (f cerca de 0 o de 1) una casi no se ve y queda en 1 cambio/s, pero nunca retrocede.
- [código] La lectura del reloj de tiempo real (0x1232a0cc, orden 0x10) redondea: suma 1 si la fracción pasa de 0x80.
- Archivo de la prueba: `prueba-dos-contadores.bin` (89 704 bytes).
- **Pasado a la app** (0.6.3, `Vault.men` / `Vault.walking`, `Source.COUNTED`): mismo método, 196 384 bytes, 21 elementos. Enviado el 2026-12-23 23:33, aceptado y puesto; el reloj siguió respondiendo.
- [código] No hay más fuentes de tiempo: revisadas las cinco categorías de `clock_data_refresh`.

## VÍA NUEVA: el teléfono empuja las posturas (2026-12-24) → en teoría 8 a 10 cambios/s
**Sin probar en el reloj.** El tope de 2/s es solo para una carátula que se mueve SOLA.
- [código] El intervalo de una regla solo se recorta (máx. 100 ms) si la fuente es de hora (`fuente & 0xF000 == 0x1000`, 0x1235c21e). Con
  cualquier otra fuente vale el del archivo: se puede poner 50 ms.
- [código] Fuente **0x3150** = calidad del aire: entero en 0x60388a80+0x46 (0x122f20d0 → 0x121f5988). Nuestra carátula no la usa.
- [código] La escribe el mensaje de clima **0F/01, etiqueta 0x0B, 2 bytes** (tabla de campos 0x123bf9f8, 0x120b4274 → 0x1236b91c).
  La app ya manda ese mensaje (`WatchLink.weather`) sin la 0x0B.
- [código] **No desgasta la memoria permanente:** el mensaje solo escribe en RAM. Graba 0x1202888c, llamada solo al apagar (0x1221ade8) y una vez
  al día a las 00:02:02 (0x1236a150). Cada mensaje además pone la hora de la consulta y dos marcas; no enciende la pantalla en el código visto.
- [código] `Choice` elige imagen con cualquier fuente (0x12299398, módulo o tabla de pasos).
- [captura del 2026-12-23] Respuesta del reloj a un mensaje: mediana 61 ms, 90 % < 134 ms (29 casos, con el enlace activo).
- Diseño: encima del muñeco actual, un `Choice(0x3150)` con imagen 0 transparente y 1..8 las posturas opacas. Si el teléfono no manda, queda el
  método de dos contadores. Al terminar, mandar 0.
- Pegas: solo con Windch conectada; la app de clima del reloj enseñaría una calidad del aire falsa mientras tanto (se oculta si vale -20 o menos);
  gasta batería en los dos.
- **FALTA SABER:** (1) ritmo real y si se ve parejo; (2) si el reloj avisa al teléfono al encender la pantalla. En el código no se ha encontrado:
  pide el clima (0x121ce068) al abrir su app de clima, la pantalla lateral y unos widgets, no al encender. Sin aviso habría que mandar siempre
  (mucha batería) o por ratos. Se puede mirar sin enviar nada: registro de la app mientras se enciende la pantalla.

- **Descartado sin llegar a probarlo en el reloj.** Hubo una carátula preparada, pero el envío rápido nunca llegó a ejecutarse: no se sabe si habría ido fluido. Ese código no está en la app.

## Estado actual (0.6.6)
- Muñeco liso, sin líneas alternas ni persianas: la mitad de las imágenes con 0x1138 detrás y la otra mitad con 0x1118 delante, punto por punto (`Vault.men`).
- 8 posturas, 2 cambios/s, vuelta en 4 s. De 12 401 puntos encendidos, entre 248 y 686 no cuadran en cada postura y copian a sus vecinos.
- [reloj] Carátula enviada, aceptada y puesta el 2026-12-24.

### Descartado en la revisión del 2026-12-24
- Barras y arcos (0x122a7178, 0x122b26a8): saltan al valor nuevo, sin animación.
- `clock_pointer_anim_*` (0x1221fff4): giro de 300 ms al entrar, solo en carátulas de fábrica.
- Regla clase 0 variante 1: texto en arco (0x12297e30), nunca se refresca. La variante 0 se refresca cada 1000 ms con su propio compás, pero solo números.
- Imágenes: el creador (0x12191648) usa siempre una imagen normal (`lv_baseimg`); nunca llama a los reproductores ezipa/agif.
- El resto de fuentes de 0x122f20d0–0x122f2458 son salud, clima, batería y conexión, o devuelven 0 fijo.
- Script: `sube.py DIR [NIVELES]` = árbol de quién llama.

## ¿Y sin ayuda del teléfono? Tope de 2 pasos por segundo (revisión del 2026-12-23)
Leídos TODOS los tipos de elemento que admite el archivo (despachador 0x1235c074):
- 2 imagen, 3 dígitos fijos: no cambian. 4 animación: no usar (arriba). 8 selector (0x1235c914): elige un contenedor.
- 9 contenedor (0x1235c9e4): crea hijos de tipo 2, 3, 4, 7 y 9; puede ser un botón que abre una app del reloj (bits 4+ de +0x2A) y,
  con el bit 0x4000, alinea un hijo tras otro. Sin animación.
- 7 reglas por clase: 0 texto, 1 número, 2 imágenes, 3 manecilla, 4 arco (`lv_sector`), 5 barra (`lv_img_bar`). Las clases 4 y 5 solo
  cambian al cambiar el dato.
- **Clase 0, texto: lo único que se mueve solo.** Si no cabe en su ancho se desliza con `lv_anim` a 25 px/s, 1 px cada vez, con pausa de 2 s
  por vuelta (0x121feb44, velocidad 0x19 en 0x1221478c). Refresco del dato cada 1000 ms sin reiniciar el deslizamiento.
  PERO el creador (0x1235c732–0x1235c7b0) nunca pasa el texto del archivo a la etiqueta: el formato se queda en `%d` (0x12217288), y
  `lv_baselabel_bind_data` no se llama desde ahí. Solo desliza **números**. No sirve para el muñeco, ni como rejilla, ni como suelo.
- Conclusión [código]: dos contadores de tiempo → 2 cambios/s es el tope para una carátula que se mueve sola. Lo que sí se puede elegir es cuánto avanza cada paso
  (8 posturas = 4 s por ciclo; 4 posturas = 2 s por ciclo, con saltos mayores).
- La 0.6.4 usó 4 posturas (1, 3, 5, 7); la 0.6.6 vuelve a las 8 (`Vault.STEPS`).

## Datos de actividad: cuáles pueden salir «--»
- Estrés 0x2608 (0x122f2364), oxígeno 0x2508 y pulso 0x2208: si valen 0 el reloj pone «sin valor» y NO dibuja lo que va detrás («(--»).
- Pasos 0x2108, % de la meta 0x2110; calorías 0x2308, **% de la meta 0x2310** (0x122f2140, 0 a 100): siempre dan número.
  RADAWAY usa 0x2310 desde la 0.6.4. 0x2318 es la meta de calorías. [suposición] 0x2408/0x2410/0x2418: ejercicio, igual.

## Correcciones a la primera versión
- «Butterfly es una app JavaScript»: falso, es código nativo.
- «El modo 4 de la manecilla podría ser suave»: falso.
- «No hay fuente subsegundo»: cierto para los ms, pero no se había visto 0x1138.
- «La tabla 4 se dibuja como tipo 3 sin temporizador»: falso; ver arriba.
