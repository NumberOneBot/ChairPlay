# Volume and brightness on game screens Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** ChairPlay darkens the shared texture by a brightness it holds and draws a volume or brightness pill over it; Bridge keeps the brightness per game, sets it once per change, and saves what ChairPlay holds.

**Architecture:** `chairplay_bridge.dll` keeps a copy of the last picture and composes every publish from it: darkened, the pill (pre-rendered by ChairPlay) blended over; a look change publishes the copy again, as the iPhone sends no frames on a still screen. ChairPlay's `GameBrightness` holds the value (telemetry `brightness` + `brightness_seq`, its bindings) and writes it to the status file; `GameOsd` renders the pill (Java2D) and times it.

**Tech Stack:** Kotlin (ChairPlay), C++ (native/bridge), React (webui), Zig + C++ (Bridge, hook).

**Spec:** `docs/superpowers/specs/2026-12-12-game-screen-osd-design.md`, mock `desktop-docs/mockups/osd-pills/index.html`.

## Global Constraints

- Shared texture only; ChairPlay's own window untouched.
- Brightness 50..100 %, step 5 %; no game: 100 %; Bridge's default for ETS2 80 %, other games 100 %.
- Pill at 480 lines, scaled by the picture's height: 220 x 46, top 16, centred, `#000` opaque, bar 9 px (track white 28 %), icon 23 px stroke 2.6; on at a step, off 2 s after the last; no fade.
- Option `bridge.osd`, default on: Integrations page, "Show volume and brightness on game screens".
- Bindings `key.brightness.up`, `key.brightness.down`, empty by default, ChairPlay group.
- Telemetry: `brightness` u32 at 224, `brightness_seq` u32 at 228, size 232. Status: `brightness` u32 at 160, size 164.
- No test pins wording or layout (CLAUDE.md); files under 300 lines (split AppControls first if it would pass 300).

## Review Focus

- A still CarPlay screen: the pill shows and hides without new iPhone frames (republish).
- ChairPlay restarted mid-game: the first record's sequence applies Bridge's saved value.
- A binding pressed with no game: the value stays 100 % and nothing is shown (no shared texture reader).
- Bridge's slider moved while a binding changed the value: the newer sequence wins, Bridge saves what the status says.
- The hook draws at full brightness, so the picture is darkened once.

---

### Task 1: Protocol fields

**Files:** `native/bridge/bridge_layout.h`, `src/main/kotlin/.../bridge/TelemetryRecord.kt`, `BridgeLayout.kt`, `native/bridge/frame.cpp`, `native/bridge/bridge.h`, `docs/INTEGRATIONS.md`, tests `TelemetryRecordTest.kt`.

**Produces:** `TelemetryRecord.brightness: GameBrightnessSet?` (`data class GameBrightnessSet(val percent: Int, val seq: Int)`), read in a record of 232 bytes with `percent` in 50..100; C `CPB_API void cpb_status_brightness(int percent)` (writes 160 under the seqlock).

- [ ] Test: a record of 232 bytes with 80 at 224 and 7 at 228 parses to `GameBrightnessSet(80, 7)`; size 224 gives null; 0 gives null; write then parse gives it back.
- [ ] Implement, run `./gradlew test --tests '*TelemetryRecordTest'`, PASS.

### Task 2: ChairPlay holds the brightness

**Files:** create `src/main/kotlin/.../bridge/GameBrightness.kt`; modify `ControlAction.kt`, `KeyControls.kt` (repeat as volume), `Control` (`BrightnessStep(steps)`), `AppControls.kt` (split out the app's own controls first if past 300), `GameTelemetry.kt`, `webui/src/pages/keyGroups.ts`; test `GameBrightnessTest.kt`.

**Produces:** `class GameBrightness(status: (Int) -> Unit, changed: (Int) -> Unit)` with `fun given(set: GameBrightnessSet?)` (applies when `seq` differs from the last; null: 100 and forgets the sequence) and `fun step(steps: Int)` (5 % a step, 50..100, no-op while no game); `val percent: Int`.

- [ ] Tests: first record applies; same sequence again does not; a step after it moves 5 and calls `status` and `changed`; clamps at 50 and 100; null resets to 100.
- [ ] Bindings: `BRIGHTNESS_UP("key.brightness.up", "", ...)`, `BRIGHTNESS_DOWN`; KeyControls test that a held key steps on every N-th repeat as volume does.
- [ ] Wire: telemetry -> `given`, `BrightnessStep` -> `step`, `status` -> `cpb_status_brightness`.

### Task 3: The pill and its timing

**Files:** create `src/main/kotlin/.../bridge/GameOsd.kt`, resources `osd/volume.png`, `osd/sun.png` (Lucide SVGs rendered white, 96 px); modify settings for `bridge.osd` (EditableSettings, SettingsTemplate, Integrations page), Volume change hook; test `GameOsdTest.kt`.

**Produces:** `class GameOsd(clock: () -> Long)` with `fun volume(fraction: Double)`, `fun brightness(fraction: Double)`, `fun pill(width: Int, height: Int): Pill?` (null when none due or `bridge.osd` off), `data class Pill(val bgra: ByteBuffer, val width: Int, val height: Int, val x: Int, val y: Int)` premultiplied; `fun due(): Long?` (nanos until it hides).

- [ ] Tests: a step shows the pill; 2 s later `pill` is null; a step meanwhile keeps it; the pill at 960 lines is twice the size and sits at y 60; off option gives null.
- [ ] Render with Java2D on `TYPE_INT_ARGB_PRE`, bilinear icon scaling.

### Task 4: Compose in the DLL and republish

**Files:** `native/bridge/frame.cpp` (+ a new `frame_look.cpp` if past 300), `bridge.h`, `BridgeNative.kt`, `FrameSink`/`WindowsGameBridge.kt`, `FrameOutput.kt`; tests `FrameOutputTest.kt`, native test if present.

**Produces:** `CPB_API int cpb_frame_look(int brightness, const void* pill_bgra, int w, int h, int x, int y)` (copies the pill; republishes the kept picture); `FrameSink.look(brightness: Int, pill: Pill?): String?`; `FrameOutput.look(...)` hands it to the worker, which also wakes when the pill is due to hide.

- [ ] Native: keep the source copy per publish; compose `dst = src * b / 100`, then `dst = pill + dst * (255 - a) / 255`.
- [ ] FrameOutput test: a look change with no new picture calls `sink.look` once from the worker.

### Task 5: Bridge and the hook

**Files:** `bridge/host/compose.zig` (brightness + seq), `bridge/host/game_settings.zig` (save on status change), the status reader in `bridge/host`, `bridge/ets/hook/hook_logic.cpp` (`fit_compute` brightness 100), tests.

- [ ] Compose test: a record carries the saved brightness and its sequence; the sequence moves when the slider sets a new value.
- [ ] Status test: a brightness in the status file other than the saved one is saved for the game.
- [ ] Hook test: `fit_compute` gives 100 whatever the screen file says.

### Task 6: Docs, check, deploy

- [ ] INTEGRATIONS (fields), SETUP (bindings, option), CHANGELOG (Added); `./gradlew check`; Bridge `build.cmd test`; deploy and the owner's check in the cab.
