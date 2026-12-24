# Research on the HONOR Choice Watch 2i system

Goal: make the Pip-Boy character walk more smoothly (more than one change per second),
like the factory face Butterfly (`60030005`).

Marks: **[code]** read in the system · **[watch]** seen on the watch · **[guess]** unchecked.

> Reviewed on 2026-12-23. The first version had mistakes; see "Corrections" at the end.

## Files
These files **are not in the repository**: they belong to HONOR. They have to be taken from your own watch or phone.

- `ota.bin`: copy of `LEWIS-WB00_1.1.0.43_OTA.apk` (the watch's system). Only read; never installed or sent.
- `sistema.bin`: unpacked. 5 826 560 of 6 963 200 bytes; the file on the phone is cut off at the end,
  so part of it is still unseen.
- 10 KB blocks in raw deflate from 0x389b6 of the ota: `[compressed size u32][0x2800 u32][data]`.
- `des/`: disassembly, address = 0x12026000 + offset.
- `des1/`: second zone, address 0x10000000 = offset 0x5502c8.
- `textos.txt`: strings with their offsets.

## Scripts (`tools` folder)
- `f.py START END` / `f1.py START END`: code with strings resolved (zone 1 / zone 2).
- `quien.py ADDR`: who calls it. `lit.py TEXT`: who uses a string.
- `tbb.py ADDR N`: jump table.
- NOTE for Git Bash: `export MSYS2_ARG_CONV_EXCL='*'` before searching for text that starts with `/`;
  otherwise it is turned into a Windows path and nothing is "found".

## Butterfly
- [code] The six factory faces are in a fixed table at 0x12575f54 (28 bytes each: name, `60030001`…`60030006`,
  pointer to their functions). Butterfly is **native code compiled into the system**. It is neither a file nor JavaScript.
- [guess] That it uses the ezipa/agif player: the system has it, but it hasn't been traced to Butterfly.

## Can our face be an internal app? Not by the normal route
- [code] The system includes a JavaScript engine (QuickJS) and at startup looks for faces in `/dynamic_app/qjs_wf/`
  and `/built_in_app/qjs_wf/` (0x12258824: `NAME/NAME_main.js` + `_thumb.bin`).
- [code] But the code seen only mounts `/dev` and a RAM disk at `/` (0x1231df22). `mountfs` for permanent
  memory exists only as a console command. It looks like an unused leftover from the chip maker's kit.
- [code] What arrives over Bluetooth doesn't go into folders: `WearSdkFileOpen` (0x121cabcc) compares the name with
  13 fixed slots (`/watchface/`, `/album_watchface/`, `firmware.bin`…) and writes to fixed areas of memory.
  Any other name → "unknown file".
- What would remain is modifying and installing the watch's system, which can brick it. DON'T.

## Engine for sent faces (`5AA53412`)
- Table reader 0x1235daf8. Tables 5 and 6 are ignored.
- **Table 4 (animation): DON'T USE.** [code] It allocates 12 bytes and copies 16 (corrupts memory → restart). Its creator
  0x1235c964 does set up a task with an interval, but without a data function, so it doesn't advance. [watch] still + restart.
- Rules (table 7), creator 0x1235c180. +0 source, +3 class, +6 interval (`ANY` in `FaceFile.kt` = 1000), +8 picture.
- Interval in classes 1–3 with a time source: 1–99 is kept; 0 or ≥100 becomes 100 ms. So it was already being checked
  10 times per second; lowering it doesn't help because the value doesn't change sooner.
- `Choice` without steps: [code] picture = value modulo number of pictures (0x12299452), so it wraps around by itself.
- Data for all classes: `clock_data_refresh` 0x1221f408.

## Milliseconds: they exist, but don't get through
- [code] The time function (0x121d7d6c → 0x10026a10) computes milliseconds with 1; with 0 it sets them to zero.
  `clock_data_refresh` calls it with **0** (0x1221f462). That is why 0x1120–0x1123 give 0 [watch: 0x1120 = 0].
- The same affects the hands: `seconds + ms/1000` with ms = 0 → they jump from second to second,
  whatever the interval. "Mode 4" is NOT smooth: it is the one that rounds. Not worth testing.

## Open route: two clocks out of step → up to 2 changes per second
- [code] Source **0x1138**: system counter in ms / 1000 (0x1221f9da → 0x100269f8). It doesn't come from the same place as
  the seconds (0x1118, real-time clock). It is set in `service_reset_time` (0x10027a34) with whole seconds.
- [guess] If both change at different moments of the second, two overlapping `Choice` give 2 changes/s.
  If they end up aligned when set, nothing is gained. The offset can't be chosen and may vary
  after a restart or a sync.
- Both are set with the same whole second, so the clock (s) changes first and the counter (u) a while
  later with the same number: (s=j, u=j-1) → (s=j, u=j). A cycle of 4 works (it divides 60 and 86400).
- **Interlaced (8 poses):** below, `Choice(0x1138)` with 4 pictures, each with two poses in even and odd lines;
  above, `Choice(0x1118)` with 2 blinds of black lines. Visible pose = 2j if only s has changed, 2j+1 when u changes.
- [watch] **WORKS** (test sent on 2026-12-23 23:19, no restart): the character is seen walking continuously.
  A (seconds) is almost always 1 ahead of B (0x1138); once they were seen equal.
- [code] **Why the offset changes:** when the screen turns on (`resume_app_when_awake`, 0x121e54fe), it calls
  `service_reset_time`, which sets B = time read, with ms = 0. B then changes exactly N seconds after turning on, and A
  whenever the real-time clock does. The offset is the fraction of a second at which the screen turned on: different each time,
  and it can NOT be chosen from a face or with the time the app sends. The two poses of each second last f and 1-f; in the
  worst case (f near 0 or 1) one is barely seen and it drops to 1 change/s, but it never goes backwards.
- [code] Reading the real-time clock (0x1232a0cc, command 0x10) rounds: it adds 1 if the fraction is above 0x80.
- Test file: `prueba-dos-contadores.bin` (89 704 bytes).
- **Moved into the app** (0.6.3, `Vault.men` / `Vault.walking`, `Source.COUNTED`): same method, 196 384 bytes, 21 elements. Sent on 2026-12-23 23:33, accepted and shown; the watch kept responding.
- [code] There are no more time sources: all five categories of `clock_data_refresh` were checked.

## NEW ROUTE: the phone pushes the poses (2026-12-24) → 8 to 10 changes/s in theory
**Not tested on the watch.** The limit of 2/s only applies to a face that moves ON ITS OWN.
- [code] A rule's interval is only capped (at 100 ms) if the source is a time one (`source & 0xF000 == 0x1000`, 0x1235c21e). With
  any other source the one in the file counts: it can be set to 50 ms.
- [code] Source **0x3150** = air quality: integer at 0x60388a80+0x46 (0x122f20d0 → 0x121f5988). Our face doesn't use it.
- [code] It is written by the weather message **0F/01, tag 0x0B, 2 bytes** (field table 0x123bf9f8, 0x120b4274 → 0x1236b91c).
  The app already sends that message (`WatchLink.weather`) without 0x0B.
- [code] **It doesn't wear out permanent memory:** the message only writes to RAM. Saving is done by 0x1202888c, called only at shutdown (0x1221ade8) and once
  a day at 00:02:02 (0x1236a150). Each message also sets the time of the query and two flags; in the code seen, it doesn't turn the screen on.
- [code] `Choice` picks a picture with any source (0x12299398, modulo or step table).
- [capture of 2026-12-23] The watch's answer to a message: median 61 ms, 90 % < 134 ms (29 cases, with the link active).
- Design: over the current character, a `Choice(0x3150)` with picture 0 transparent and 1..8 the opaque poses. If the phone sends nothing, the
  two-counter method remains. When finished, send 0.
- Drawbacks: only with Windch connected; meanwhile the watch's weather app would show a false air quality (hidden if it is -20 or less);
  it uses battery on both.
- **STILL UNKNOWN:** (1) the real rate and whether it looks even; (2) whether the watch tells the phone when the screen turns on. It wasn't found in the code:
  it asks for the weather (0x121ce068) when opening its weather app, the side screen and some widgets, not when turning on. Without that it would have to send all the time
  (a lot of battery) or in bursts. It can be checked without sending anything: the app's log while the screen is turned on.

- **Dropped without being tested on the watch.** A face was prepared, but the fast sending never got to run: it is not known whether it would have been smooth. That code is not in the app.

## Current state (0.6.6)
- Solid character, without alternate lines or blinds: half of the pictures with 0x1138 behind and the other half with 0x1118 in front, point by point (`Vault.men`).
- 8 poses, 2 changes/s, a full cycle in 4 s. Of 12 401 lit points, between 248 and 686 are not right in each pose and copy their neighbors.
- [watch] Face sent, accepted and shown on 2026-12-24.

### Ruled out in the review of 2026-12-24
- Bars and arcs (0x122a7178, 0x122b26a8): they jump to the new value, without animation.
- `clock_pointer_anim_*` (0x1221fff4): a 300 ms turn on entry, only in factory faces.
- Rule class 0 variant 1: text on an arc (0x12297e30), never refreshed. Variant 0 refreshes every 1000 ms at its own pace, but only numbers.
- Pictures: the creator (0x12191648) always uses a plain picture (`lv_baseimg`); it never calls the ezipa/agif players.
- The remaining sources at 0x122f20d0–0x122f2458 are health, weather, battery and connection, or return a fixed 0.
- Script: `sube.py ADDR [LEVELS]` = tree of callers.

## And without the phone's help? A limit of 2 steps per second (review of 2026-12-23)
ALL the element types the file allows were read (dispatcher 0x1235c074):
- 2 picture, 3 fixed digits: they don't change. 4 animation: don't use (above). 8 selector (0x1235c914): picks a container.
- 9 container (0x1235c9e4): creates children of types 2, 3, 4, 7 and 9; it can be a button that opens an app on the watch (bits 4+ of +0x2A) and,
  with bit 0x4000, lines up one child after another. No animation.
- 7 rules by class: 0 text, 1 number, 2 pictures, 3 hand, 4 arc (`lv_sector`), 5 bar (`lv_img_bar`). Classes 4 and 5 only
  change when the value changes.
- **Class 0, text: the only thing that moves by itself.** If it doesn't fit its width it scrolls with `lv_anim` at 25 px/s, 1 px at a time, with a 2 s pause
  per loop (0x121feb44, speed 0x19 at 0x1221478c). The value refreshes every 1000 ms without restarting the scroll.
  BUT the creator (0x1235c732–0x1235c7b0) never passes the file's text to the label: the format stays as `%d` (0x12217288), and
  `lv_baselabel_bind_data` isn't called from there. It only scrolls **numbers**. No use for the character, as a grid, or as a floor.
- Conclusion [code]: two time counters → 2 changes/s is the limit for a face that moves on its own. What can be chosen is how far each step goes
  (8 poses = 4 s per cycle; 4 poses = 2 s per cycle, with bigger jumps).
- 0.6.4 used 4 poses (1, 3, 5, 7); 0.6.6 goes back to all 8 (`Vault.STEPS`).

## Activity values: which ones can show "--"
- Stress 0x2608 (0x122f2364), oxygen 0x2508 and heart rate 0x2208: if they are 0 the watch shows "no value" and does NOT draw what comes after ("(--").
- Steps 0x2108, % of the goal 0x2110; calories 0x2308, **% of the goal 0x2310** (0x122f2140, 0 to 100): they always give a number.
  RADAWAY has used 0x2310 since 0.6.4. 0x2318 is the calorie goal. [guess] 0x2408/0x2410/0x2418: exercise, the same.

## Corrections to the first version
- "Butterfly is a JavaScript app": false, it is native code.
- "Mode 4 of the hand might be smooth": false.
- "There is no sub-second source": true for the ms, but 0x1138 hadn't been noticed.
- "Table 4 is drawn as type 3 without a timer": false; see above.
