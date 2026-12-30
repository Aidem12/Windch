# Windch

Android app to create watch faces and send them to a **HONOR Choice Watch 2i** or a **HONOR Watch X5i** already paired with the phone, and to use the watch without HONOR Health.

<p align="center"><img src="docs/pip-boy.png" width="260" alt="Pip-Boy watch face with the walking character"> <img src="docs/editor.png" width="225" alt="The watch face editor"></p>

<p align="center"><img src="docs/faces.png" width="520" alt="Included watch faces"></p>

Download it from [Releases](https://github.com/Aidem12/Windch/releases/latest).

Built from [WavesApp](https://github.com/Aidem12/WavesApp) (theme, buttons and animations; BSD license, see `LICENSE`).
It used to be called «Carátulas»; internally it is still `io.github.aidem12.caratulas`, so updates install over it without losing what is saved.

**The app is in Spanish and in English.** It starts in Spanish; the "English" button at the top of the gallery changes it, and "Español" changes it back. This document gives the on-screen names in Spanish where they are needed.

> Personal project, not affiliated with HONOR or Bethesda. Only tested with a HONOR Choice Watch 2i and a Redmi Note 11 (Android 13). On the X5i only making and sending faces has been tested, with a Samsung phone (Android 16). Use it at your own risk.

## Install

Requires Android 9 or later.

### From a PC, over USB (recommended)

1. On the phone, turn on **Developer options** (tap the build number seven times; on Xiaomi, the MIUI version) and, inside them, **USB debugging**. On Xiaomi, also turn on **Install via USB**.
2. On the PC, download Android's [Platform-Tools](https://developer.android.com/tools/releases/platform-tools), which include `adb`.
3. Connect the phone, accept the debugging prompt and, in the folder that contains the APK, run:

   ```
   adb install -r Windch.apk
   ```

4. On Xiaomi, a prompt shows on the phone for about 10 seconds: accept it.

`-r` updates the app and keeps your saved data. If `adb` is not recognized, use its full path; if the phone is not found, check it with `adb devices`.

### Opening the APK on the phone

Play Protect may block `Windch.apk` when it is opened directly on the phone. The app asks to read notifications, to pass them on to the watch and to know which song is playing, and Play Protect distrusts that permission in apps that don't come from a store. There is no need to turn Play Protect off: install it with the command above.

If the phone doesn't block it, Android will ask you to allow the browser or file manager to install apps.

### After installing

- If Android 13 or later says **"Restricted setting"** when you grant notification access, open the app's info page, tap ⋮ and choose "Allow restricted settings".
- The watch talks to one app at a time. If HONOR Health is holding the connection, close it with "Force stop"; Windch takes you to that screen.
- For the weather, choose your city in **Reloj › Tiempo** (Watch › Weather).

## What it does

- **Gallery**: the watch faces saved on the phone, drawn as they will look on the watch.
- **Editor**: tap a part to select it, drag it to move it and pinch to resize it. The background can be a photo, a color, a gradient or a drawing;
  the time in digits, with hands (8 styles, with or without a second hand) or both; weekday in the language of the app, date, seconds, AM/PM, temperature with the weather icon, battery, steps
  (also as a ring towards the goal), calories, distance, heart rate, oxygen and stress. Size, width and height of the time are separate; each value has its own digits. Edits are saved automatically.
  Battery, steps, calories and their goals can also be a line that bends around a corner of the screen and fills up, with the number or an icon inside.
- **Pip-Boy** (`Vault.kt`, background `Vault`): the tabs and the walking character stay in place; each value is a normal part of the editor and can be dragged. Its color changes everything at once.
  For this face, any value can have text before and after the number ("STIMPAK (76)") and a larger icon, and the temperature shows a sun from 7:00 to 18:59 and a moon the rest of the time. In 12-hour format, `0x1108` gives 9 both at 9:00 and at 21:00: that is why the picture holds both in alternate lines and AM/PM (`0x1310`) covers the wrong one (**not confirmed on the real watch**).
  The character takes up to two steps per second through 8 poses, so a full cycle lasts 4 s; with `STEPS = 4` in `Vault.kt` it uses `1`, `3`, `5` and `7.png` and lasts 2 s, with bigger jumps. The eyes are always open: `4`, `5` and `6.png` use the ones from `3.png`. RADAWAY is the percentage of the calorie goal (`0x2310`), which always has a value; stress does not. The watch counts seconds twice (`0x1118`, the clock, and `0x1138`, its own counter) and they change at different moments: half of the pictures follow the counter and the other half, on top, follow the clock. Since 0.6.5 the character is solid, without lines: where the two steps of a second match, the top picture hides what is behind; where they don't, it lets it show (`Vault.men`; at most 5 % of the points can't be right in every step and copy their neighbors). The rhythm between the two steps changes each time the screen turns on (`service_reset_time`) and can't be chosen. Method confirmed on the watch on 2026-12-23 with a test face; see [the research notes](docs/RESEARCH.md). The percentage of the step goal (`0x2110`) does work as a number on the watch.
- **Undo**: a face that came with the app can go back to how it was ("Restaurar", on its page), and the ones deleted can be brought back ("Recuperar carátulas borradas", at the end of the gallery). The rest are left alone.
- **Depth**: the time can go behind what is in the foreground. The foreground is found with Google's recognizer (on the phone), by brightness, or by painting it.
  The watch file format doesn't change: each of the 40 digits has the hidden area cut out for its position.
- **On the watch**: the faces stored on it, to switch to another one or delete a downloaded one. It doesn't delete the factory ones or the one in use.
- **Health**: steps, distance, calories, heart rate, oxygen, sleep and workouts counted by the watch, stored only on this phone.
- **Watch**: find the watch (01/46 `{01:01}` rings, `{01:00}` stops; the watch reports with 01/45 if someone stops it), automatic measurements (heart rate, oxygen, sleep and stress, which the watch calls "pressure": 20/09 with state 1 on, 2 off), alarms, contacts, weather, music, find the phone, goal and personal data.
- **Outdoor workouts**: the watch has no GPS; it asks for the position with 18/02, says what it understands with 18/01, and the app sends it every second with 18/03 (`Gps.kt`). Coordinates go with the last byte first, unlike everything else. Format read in Gadgetbridge; **not yet confirmed on the real watch**.
- **Alerts** (in Health, `Guard.kt`): learns the resting heart rate of the last 14 days (at least 3 days and 200 minutes without steps) and warns if it stays out of range for several minutes, or if two oxygen readings are below 90 %. It also sets the limits on the watch itself (07/1d high heart rate, 07/22 low, 07/25 oxygen). It is not a medical device.
- **Music**: 25/02 carries the state with Android's numbers (3 playing, 2 paused). The song needs notification access.
- **Notifications**: sends the watch the notifications of the chosen apps and calls from WhatsApp and similar apps. Phone calls ring through Android's hands-free profile.
- **Sending**: over Bluetooth. Each face sent takes the place of the previous one made here
  (`801043357`) and leaves the others alone.

The watch holds 5 downloaded faces; with those it won't take a new one (it answers `000222e9`, the same as when the face being replaced is in use).

The watch talks to one app at a time: with "Mantener la conexión" (keep the connection) on, HONOR Health doesn't sync, and what one app collects the other doesn't get.

HONOR Health usually holds the connection to the watch. To send a face it has to be closed with "Force stop"; the app takes you to that screen.

The internet is used for the weather of the chosen city (Open-Meteo); Google's photo recognizer may send its own statistics. Health and watch data don't leave the phone.

Unsolved: the format in which the watch delivers its stress history (it is written to the log).

## Build

`bash build.sh` copies the project to a folder with a short path (`CARATULAS_BUILD`, or `%LOCALAPPDATA%\Temp\caratulas-build`) and builds it there.
Tests: `bash build.sh :app:testCompletaDebugUnitTest`.

It needs Windows with Git Bash, JDK 17 and the Android SDK. APKs are signed with each PC's debug key: one built elsewhere won't install over the one from Releases.

The `ensayo` (trial) build type (`:app:assembleCompletaEnsayo`) is as fast as `release` and adds the tools in `src/debug` for testing with the real watch over ADB.

## Files

| File | What it does |
|---|---|
| `Ezip.kt` | Compresses pictures into the watch's format and reads them back to check them |
| `FaceFile.kt` | Builds the `.bin` from any list of elements (self-imposed limit: 330 KB plus the hands); if it is too big, lowers the background quality. It only uses the start of the header and the corners from `assets/plantilla.bin` |
| `Indexed.kt`, `Ajpg.kt` | The two kinds of picture of the X5i: 256 colors for the big ones, JPEG with opacity for the small ones |
| `Pieces.kt` | The hands and the weather icons (all in a single color, that of the face) |
| `Vault.kt` | The Pip-Boy background: what never changes, the character's steps (`assets/fotos/pip`), the sun and the moon |
| `Gif.kt` | Reads a GIF; no screen uses it yet |
| `Gps.kt` | The phone's position for workouts |
| `Painter.kt` | Draws each piece; the preview uses the same pieces |
| `WatchLink.kt` / `Watch.kt` | The conversation with the watch / the Bluetooth connection and its errors |
| `Patterns.kt` | The drawn backgrounds and what goes in front of the time |
| `Depth.kt`, `Subject.kt` | The time behind the picture: controls and recognition |
| `Setup.kt`, `Remote.kt`, `Weather.kt`, `Workout.kt` | Watch settings, music and lost phone, weather, workouts |
| `Language.kt` | Spanish or English. Every text on screen is written in both, side by side: `tr("Borrar", "Delete")` |
| `Numerals.kt` | The digits drawn by the app |
| `Live.kt`, `Health.kt`, `Notices.kt` | The permanent connection, health data and notifications |
| `Editor.kt`, `Gallery.kt`, `FaceScreen.kt`, `ShelfScreen.kt`, `HealthScreen.kt`, `WatchScreen.kt`, `NoticeScreen.kt` | The screens |

## Watch face format

Header up to `0xb0`; ten pairs (how many, where) by type: 0 elements, 2 single pictures, 3 picture sets, 4 animations, 7 rules (seen on other watches with the same kind of file, `5AA53412`: 5 Lua programs, 8 selectable parts, 9 touch areas). Each entry: `id, 0, where, size`.

A rule says which value is shown (`Source` in `FaceFile.kt`), with which pictures and how. Hands are 40 × 390, uncompressed (RGB565 and opacity), and turn around (20, 195). The turn can be multiplied (28800 tenths of a degree per minute = 8 turns, tested on 2026-12-23 without a restart), but the second hand moves in jumps: one per second, 48° in that case. Nothing that depends on the seconds changes faster than that. The value `0x1120` (milliseconds?) stays at 0 on this watch, so it is no use for animating (the system asks for the time without milliseconds; details in [the research notes](docs/RESEARCH.md)).

An animation is 12 bytes: picture set (4), how many (2), milliseconds per picture (2), repetitions (2) and two zeros. Read in [openmemeband](https://github.com/TouchTechClub/openmemeband) and [band10-toolkit](https://github.com/utsabfdahal/band10-toolkit), for a Xiaomi Band 10; **it doesn't work on this watch for now**: with repetitions = 0 and with 0xFFFF (a single small ball and nothing else, 2026-12-23) it accepts the face and doesn't restart, but the picture stays still. Butterfly, which does move, is the factory face `60030005`: it is programmed into the system, not a face file.

**Don't use it**: the three times another face was sent while one with this table was showing, the watch dropped the connection halfway (at least once it restarted and went back to a factory face); this hasn't happened when replacing faces without it. It also restarted when a factory face was selected from the app: it fails when such a face leaves the screen, but after the restart the new one is in place. That is why the six-character test (repetitions 0xFFFF and 20, values `0x1119` and `0x1120`) was never seen: those values remain untested. Before replacing such a face, switch to another one on the watch.

Text after a number is centered vertically with the digits: both pictures must have the same height.

`tools/verifica2.py file.bin preview.png` reads and draws it with separate code.

### On the X5i

Same screen (390 × 450), same conversation and same header, tables and rules, but other pictures. Read in two of its faces from HONOR Health and confirmed on the watch on 2026-12-30 with digits, hands and the Pip-Boy. `Watch.kt` chooses the kind of file by the Bluetooth name (`Format.of`).

- The version sent starts with `qxzhzn.4.0.` (`qxzhzn.2.0.` on the 2i).
- Big pictures: the 12-byte LVGL 9 header (type `0x0A`, each row rounded up to 64 bytes), 256 colors of 4 bytes (blue, green, red, opacity) and one byte per point, uncompressed.
- Small pictures: `AJPG`, width and height (multiples of 16), size of the opacity, `1`, the padding to the right and below; then the opacity in pairs (value, times), 4 bits per point with the low half first, and a JPEG without subsampling. Those of the hands have `0x0101` instead of `1` and 8 bits of opacity.
- The head of a picture is `0x28`, and that of a set `0x00020028 | how many << 8`.
- Each element also says its size (height << 16 | width), and the pictures chosen by steps have 0 in the second word of the rule.
- The background goes in six pieces that a group (type 9) puts together. The preview is 242 × 280.
- The largest face seen took 504 900 bytes: that is the limit the app sets itself.
- Table 4 animations are not sent to it. The Pip-Boy doesn't use them.

## Documentation and tools

- [`docs/RESEARCH.md`](docs/RESEARCH.md): what was found out about the watch's system and animations.
- [`tools/`](tools/README.md): the Python scripts used to understand the protocol, the face file and the system.

## Credits

- The Honor/Huawei Link protocol and the authentication constant are known thanks to [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) (AGPL).
- The `5AA53412` face format, with help from [openmemeband](https://github.com/TouchTechClub/openmemeband) and [band10-toolkit](https://github.com/utsabfdahal/band10-toolkit).
- Weather: [Open-Meteo](https://open-meteo.com/).
- Vault Boy and Pip-Boy belong to Bethesda; the pictures of that face are not covered by this project's license.
