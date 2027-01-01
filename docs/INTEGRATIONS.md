# Integrations with other apps

ChairPlay offers two experimental interfaces to other apps on the same PC, such as a game mod, a plugin, or a telemetry tool:

- **CarPlay picture:** ChairPlay publishes the main CarPlay screen as a named Direct3D 11 shared texture, with a status file that says whether a picture is there, its size, the texture's current name, and whether the car's display should show CarPlay or its own screen. Another app can show it on a screen of its own, for example a car's center display in a racing game.
- **Telemetry from other apps:** another app writes into a telemetry file CarPlay's knob and buttons, the car's position, heading, and speed (and optionally rpm, gear, red line, the pedals, the steering wheel, and the top speed), or both. The knob and buttons work CarPlay as the keys do; with GPS spoofing on, ChairPlay moves its GPS car to the position, and the iPhone navigates by it.

Both work through Windows shared memory and a DXGI shared resource. The other app needs no ChairPlay code; everything it needs is the names and byte layouts below. The C definitions are in [`native/bridge/bridge_layout.h`](../native/bridge/bridge_layout.h).

This is interface version 1. It is experimental: the names and layouts stay as described while the version is 1 (see [Compatibility](#compatibility)), but the behavior around them may still change.

## Turn them on

Both switches are in the settings, on the **Application** page under **Integrations**. Both are off by default; off, ChairPlay creates no device, texture, or thread for them. The picture's [status file](#status-file) is there whenever ChairPlay runs.

| Row | Switch | Setting | Needs |
|---|---|---|---|
| CarPlay picture | Publish as a shared texture | `bridge.picture` | nothing else |
| Telemetry | Receive from other apps | `bridge.telemetry` | nothing else; the position moves the GPS car only with GPS spoofing on (**Enable spoofing** on the GPS page, `gps.enabled`) |

The **Overlay indicators** row (`bridge.osd`) draws a bar into the shared picture for 2 s when the volume or the [brightness](#screen-brightness) changes: **Pill** (the default) under the picture's top edge, **Notch** on it, or **Off**; it works with **Publish as a shared texture** on.

Both apply at once. The iPhone learns of the spoofed GPS when it connects, so after turning GPS spoofing on, reconnect (Ctrl+R).

## Common rules

- All objects are in the user's session namespace (`Local\`). The other app runs in the same Windows session as ChairPlay, and at the same privilege level: a file created by an elevated (administrator) process may not open from a normal one.
- Only one ChairPlay runs at a time, so the names are fixed.
- The status file is 256 bytes, the telemetry file 512. All numbers are little-endian. Every field sits at an offset that is a multiple of its size, so a plain C struct (or a LuaJIT FFI struct) matches the layout without packing.
- Text is UTF-8 in a fixed-size field, ended by a zero byte.
- Each file has one writer and protects its records with a seqlock in `seq` (offset 8): the writer makes `seq` odd, writes the fields, then makes `seq` even again. A reader copies the record and keeps the copy only if `seq` was even before the copy and did not change during it; otherwise it tries again or skips this read.
- A reader checks `magic` and `version` first and ignores a record whose values differ.

## CarPlay picture

### Names

| Object | Name |
|---|---|
| Status file (file mapping) | `Local\ChairPlay.Bridge.v1` |
| Texture | `ChairPlay.Main.v1.<generation>`, for example `ChairPlay.Main.v1.1`; always take the current name from the status file's `textureName` |

The texture name has no `Local\` prefix: pass it as it is to `OpenSharedResourceByName`. In Lua for Assetto Corsa's Custom Shaders Patch, both `ui.SharedTexture(name)` and `ac.readMemoryMappedFile(name, layout)` take the names without `Local\`.

### Status file

ChairPlay creates `Local\ChairPlay.Bridge.v1` as it starts, with **Publish as a shared texture** on or off, keeps it while it runs, and is its only writer. Open it read-only with `OpenFileMappingW(FILE_MAP_READ, FALSE, L"Local\\ChairPlay.Bridge.v1")`. If it does not exist, ChairPlay is not running, or it is a version before 1.1.3, which creates the file only while sharing is on; try again later, for example once a second.

| Offset | Type | Field | Meaning |
|---:|---|---|---|
| 0 | u32 | `magic` | `0x52425043` ("CPBR" in memory) |
| 4 | u16 | `version` | 1 |
| 6 | u16 | `size` | Bytes of defined fields: 172 in version 1 (136 before `screen`, 140 before `uiPort`, 160 before `brightness`, 164 before `signal`, 168 before `appBrightness`) |
| 8 | u32 | `seq` | Seqlock: odd while ChairPlay writes |
| 12 | u32 | `state` | 0 no picture, 1 waiting for the iPhone, 2 picture flowing, 3 picture still |
| 16 | u32 | `generation` | Goes up each time ChairPlay makes a new texture |
| 20 | u32 | `width` | Texture width, px |
| 24 | u32 | `height` | Texture height, px |
| 28 | i32 | `safeX` | Safe area left edge, px |
| 32 | i32 | `safeY` | Safe area top edge, px |
| 36 | i32 | `safeW` | Safe area width, px |
| 40 | i32 | `safeH` | Safe area height, px |
| 44 | u32 | `dxgiFormat` | 87, `DXGI_FORMAT_B8G8R8A8_UNORM` |
| 48 | u32 | `adapterLuidLow` | `LUID.LowPart` of the GPU the texture is on |
| 52 | i32 | `adapterLuidHigh` | `LUID.HighPart` of that GPU |
| 56 | u64 | `frameCounter` | Goes up by one with each new picture in the texture |
| 64 | u32 | `streamFps` | Pictures in the last second |
| 68 | u32 | `producerPid` | ChairPlay's process ID |
| 72 | char[64] | `textureName` | The current texture's name, UTF-8, zero-ended; empty when there is none |
| 136 | u32 | `screen` | What the car's display shows: 0 CarPlay (the texture), 1 the car's own screen, 2 your app's own screen; see [The car's own screen](#the-cars-own-screen) |
| 140 | u32 | `uiPort` | The port of ChairPlay's settings page and its local HTTP API, at `http://127.0.0.1:<uiPort>/` |
| 144 | char[16] | `appVersion` | ChairPlay's version, such as `1.1.3`, UTF-8, zero-ended; empty for a development build |
| 160 | u32 | `brightness` | The shared picture's brightness ChairPlay holds, percent, from `bridge.brightness.min` to 100; 0 before it took one from an app; see [Screen brightness](#screen-brightness) |
| 164 | u32 | `signal` | The phone's cellular signal for the car to show, its bars plus one: 1 none to 5 all four; 0 while not known. The phone does not tell the network's type |
| 168 | i32 | `appBrightness` | The steps of the brightness bindings while your app's own screen showed, added up since ChairPlay started: 1 for each step up, -1 for each step down; see [Screen brightness](#screen-brightness) |
| 172 | — | reserved | Zero, up to byte 256 |

`uiPort` and `appVersion` are for an app that starts or works ChairPlay, such as a launcher; read them in a record whose `size` is 160 or more. The API takes requests that name `127.0.0.1:<uiPort>` or `localhost:<uiPort>` in their `Host` header, and a POST only with `Content-Type: application/json`. Its requests are in [Local API](#local-api).

### States

| `state` | Meaning | Show |
|---:|---|---|
| 0 | No picture: sharing is off, or it failed | Your own picture |
| 1 | Waiting: sharing is on, but no CarPlay session is running, or the GPU device is being made again | Your own picture |
| 2 | A picture is flowing | The texture |
| 3 | Still: the session runs, but no new picture came for over a second | The texture |

State 3 is not a failure. CarPlay sends no pictures while its screen does not change, and the texture keeps the last one. When sharing is turned on while the screen is still, ChairPlay asks the iPhone for a new picture, so the texture fills at once.

When ChairPlay turns sharing off or closes normally, it writes `state = 0` and an empty `textureName`, and releases the texture; the file stays while ChairPlay runs. If ChairPlay ends without that (it crashed or was killed), the file still says what it said last: treat a `producerPid` that is no longer a running process as state 0, and as ChairPlay not running.

### The car's own screen

ChairPlay decides what the car's display shows as a car's head unit does, and says it in `screen`. Show the texture while `screen` is 0, and the display's own content while it is 1, for example the car's original screen texture.

Your app can add a screen of its own, for example a dashboard it draws: set bit 21 of the telemetry's `flags` in every update while it has one. The **Car screen** input then goes from CarPlay to your app's screen, to the car's own, and back to CarPlay; `screen` is 2 while your app's screen shows. When an update comes without the bit, the car's own screen takes its place. While no iPhone is connected, show your app's screen in CarPlay's place, at `screen` 0 too: the input then goes between it and the car's own.

| Event | `screen` |
|---|---|
| CarPlay's car button (the first app on its home screen, ChairPlay's armchair here), or Back on CarPlay's home screen with **Back button leaves CarPlay** on (it is off by default, and Back there stays in CarPlay). With **Show the car button** off under **Car button** on the CarPlay page, CarPlay has no such button and Back there stays in CarPlay: neither changes `screen` | 1: the car's own screen |
| The app's car button (bit 15 of the telemetry's `buttons`, see [Controls](#controls)) | 1: the car's own screen |
| The app's button for its own screen (bit 16 of the telemetry's `buttons`), while the app has one | 2: the app's own screen |
| Siri or a phone call, while another screen shows | 0 for as long as it lasts, then 1 or 2 again, as CarPlay borrows a car's screen |
| The app's CarPlay button (bit 14 of the telemetry's `buttons`, see [Controls](#controls)) | 0: CarPlay |
| ChairPlay's window showing CarPlay again (Esc or **Show CarPlay** over its settings) | 0: CarPlay |

- `screen` is 0 each time ChairPlay creates the file.
- The iPhone keeps sending pictures meanwhile, so the texture is current as soon as you show it again.
- The armchair's picture and name are `car.icon` and `car.label` in ChairPlay's settings file; the iPhone takes them when it connects.

### Opening the texture

1. Read the status. In states 2 and 3, with a non-empty `textureName`, open the texture: `ID3D11Device1::OpenSharedResourceByName(name, DXGI_SHARED_RESOURCE_READ, __uuidof(ID3D11Texture2D), ...)`. D3D12 gets a handle for the name with `ID3D12Device::OpenSharedHandleByName` and opens it with `OpenSharedHandle`; Vulkan and OpenGL go through `VK_KHR_external_memory_win32` and `WGL_NV_DX_interop2`.
2. The texture opens only on the same GPU. ChairPlay makes it on the high-performance adapter (`IDXGIFactory6::EnumAdapterByGpuPreference` with `DXGI_GPU_PREFERENCE_HIGH_PERFORMANCE`). Compare your device's adapter LUID (`DXGI_ADAPTER_DESC::AdapterLuid`) with `adapterLuidLow` and `adapterLuidHigh`; on a laptop with two GPUs, run your app on the high-performance one.
3. When `generation` or `producerPid` changes, release the texture you hold and open the one `textureName` names now.

ChairPlay makes a new texture, under the next generation, when the picture's size changes and when the GPU device is lost (a driver reset). It releases the previous texture on the first new picture at least one second later, so a reader has time to switch. Generations go on across turning sharing off and on and while a reader holds the status file: a name is never used for a second texture.

If the device is lost, the status says state 1 with an empty name until the new device has a picture; it then carries the new device's LUID. If ChairPlay cannot make a new device, it writes state 0 and stops sharing until the switch is turned off and on.

### The picture

- Format `DXGI_FORMAT_B8G8R8A8_UNORM`, alpha 255, one mip level, bound as a shader resource.
- Its size is the CarPlay video stream's (for example 800x480): read it from `width` and `height`, or from the texture.
- It is the iPhone's picture only, with the same colors as in the ChairPlay window and none of ChairPlay's own overlays. While CarPlay connects again, it shows ChairPlay's icon and Connecting on black, for up to 30 s; while ChairPlay closes, Shutting down, till its process ends.
- Only the main CarPlay screen is published, not the AltScreen.
- ChairPlay writes each new picture into a private texture and copies it into the shared one with one `CopyResource`, then flushes. There is no keyed mutex or other synchronization: nobody waits on anyone, and a reader may rarely see a torn picture. `frameCounter` tells a reader when a new picture arrived.

### Safe area

`safeX`, `safeY`, `safeW`, and `safeH` are the part of the picture where CarPlay keeps its controls: the CarPlay display size less the safe area margins set in ChairPlay (`display.safe.top`, `bottom`, `left`, and `right`), scaled to the texture's size. With no margins they cover the whole texture. Show the whole texture or only the safe area, as fits your screen.

## Telemetry

### Name and creation

| Object | Name |
|---|---|
| Telemetry file (file mapping) | `Local\ChairPlay.Telemetry.v1` |

Whoever opens it first creates it: ChairPlay when **Receive from other apps** is on, or the other app. ChairPlay creates it zeroed and never writes to it. Create or open it with `CreateFileMappingW(INVALID_HANDLE_VALUE, NULL, PAGE_READWRITE, 0, 512, L"Local\\ChairPlay.Telemetry.v1")` and map it with `FILE_MAP_WRITE`. The file lasts while either side holds it.

One app writes at a time. Two writers at once are not supported.

### Layout

| Offset | Type | Field | Meaning |
|---:|---|---|---|
| 0 | u32 | `magic` | `0x54435043` ("CPCT" in memory); 0 while no app has written |
| 4 | u16 | `version` | 1 |
| 6 | u16 | `size` | Bytes of defined fields: 512 in version 1 (96 before the pedals and the wheel, 108 before the top speed, 112 before the controls, 128 before the car's display, 140 before the display's options, 144 before the touch, 156 before the input profile, 172 before the mouse wheel, 176 before the profile over it, 192 before the brightness, 200 before the head, 236 before the cab's box, 253 before the display's height, 256 before the safe areas, 362 before the speakers) |
| 8 | u32 | `seq` | Seqlock: odd while the app writes |
| 12 | u32 | `counter` | The app adds one with each update; ChairPlay judges freshness by its changes, not by a clock |
| 16 | u32 | `flags` | Bit 0 (1): `rpm` is given. Bit 1 (2): `gear` is given. Bit 2 (4): paused, for example in a menu or a replay. Bit 3 (8): `redline` is given. Bit 4 (16): `throttle` is given. Bit 5 (32): `brake` is given. Bit 6 (64): `steer_degrees` is given. Bit 7 (128): `top_speed` is given. Bit 8 (256): the position is given: `speed`, `heading`, `latitude`, and `longitude`. Bit 9 (512): the controls are given: `buttons` and the three steps. Bit 10 (1024): the car's display is given: `display_width`, `display_height`, `display_width_mm`, and `display_options`. Bit 11 (2048): the car's theme is given. Bit 12 (4096): the theme is dark, light without it; read only with bit 11. Bit 13 (8192): the touch is given: `touch_x`, `touch_y`, and `touch_down`. Bit 14 (16384): `speed` is given without a place, for the gauges; see [Gauges](#gauges). Bit 15 (32768): `profile` is given; see [Input profile](#input-profile). Bit 16 (65536): the car is switched on, for its music; see [Pause](#pause). Bit 17 (131072): the player's head is given: `head_x` to `head_up_z`; see [The player's head](#the-players-head). Bit 18 (262144): the cab's box is given: `cab_left` to `cab_high_step`. Bit 19 (524288): the car's screen is off, the car switched off, or your app's window is not in front; see [Input profile](#input-profile). Bit 20 (1048576): the car's speakers are given: `speaker_left` and `speaker_right`; see [The player's head](#the-players-head). Bit 21 (2097152): your app has a screen of its own for the car's display; see [The car's own screen](#the-cars-own-screen) |
| 20 | i32 | `gear` | −1 reverse, 0 neutral, 1 and up forward gears |
| 24 | f64 | `speed` | m/s, signed: below 0 is reversing. Required with bit 8 or bit 14 |
| 32 | f64 | `heading` | Degrees clockwise from true north, 0 to 360. Required with bit 8 |
| 40 | f64 | `latitude` | WGS84 degrees, −90 to 90. Required with bit 8 |
| 48 | f64 | `longitude` | WGS84 degrees, −180 to 180. Required with bit 8 |
| 56 | f32 | `rpm` | Engine speed, rpm |
| 60 | f32 | `redline` | The rpm where the tachometer's red zone starts |
| 64 | char[32] | `source` | The app's name, UTF-8, zero-ended, for ChairPlay's log (for example "Assetto Corsa") |
| 96 | f32 | `throttle` | The accelerator pedal, 0 released to 1 fully pressed |
| 100 | f32 | `brake` | The brake pedal, 0 released to 1 fully pressed |
| 104 | f32 | `steer_degrees` | The steering wheel's angle in degrees, below 0 to the left, as far round as the game turns it (±450 on a 900° wheel) |
| 108 | f32 | `top_speed` | The car's top speed, m/s, for the speedometer's scale |
| 112 | u32 | `buttons` | The buttons held now, one bit each; see [Controls](#controls) |
| 116 | i32 | `knob_steps` | The knob's turns so far: add one for each step forward, take one for each step back |
| 120 | i32 | `zoom_steps` | The AltScreen map's zoom steps so far: add one to zoom in, take one to zoom out |
| 124 | i32 | `volume_steps` | ChairPlay's volume steps so far: add one for louder, take one for quieter |
| 128 | u32 | `display_width` | The car's display: CarPlay's picture width, px, even; see [The car's display](#the-cars-display) |
| 132 | u32 | `display_height` | CarPlay's picture height, px, even |
| 136 | u32 | `display_width_mm` | The display's physical width, mm, from which the iPhone picks CarPlay's scale |
| 140 | u32 | `display_options` | Bit 0 (1): the driver sits on the right. Bits 1–2: the dock, 0 (0) auto, 1 (2) driver side, 2 (4) bottom. Bit 3 (8): the car's CarPlay has rounded corners. Bit 4 (16): CarPlay draws black outside the safe area, its wallpaper and map without it. Bits 5–6: the car's touchscreen, 0 (0) not given, 1 (32) swipes, 2 (64) only taps, 3 (96) none |
| 144 | f32 | `touch_x` | The finger's place across CarPlay's picture, 0 at its left edge to 1 at its right; see [Touch](#touch) |
| 148 | f32 | `touch_y` | The finger's place down the picture, 0 at its top edge to 1 at its bottom |
| 152 | u32 | `touch_down` | 1 while the finger is on the screen, 0 when it is lifted |
| 156 | char[16] | `profile` | The input profile ChairPlay uses while the app sends it: Latin letters, digits, spaces, hyphens, and underscores, 15 at most, zero-ended. Required with bit 15 |
| 172 | i32 | `wheel_notches` | A mouse wheel's notches over a picture of CarPlay so far: add one for each notch down, take one for each notch up; read with bit 9; see [Controls](#controls) |
| 176 | char[16] | `profile_over` | An input profile held over `profile`, its bindings first, as `profile` is written; read with bit 15; see [Input profile](#input-profile) |
| 192 | u32 | `brightness` | The shared picture's brightness for ChairPlay to take, 1 to 100 percent, raised to `bridge.brightness.min`; see [Screen brightness](#screen-brightness) |
| 196 | u32 | `brightness_seq` | Changes each time `brightness` is to be taken anew |
| 200 | f32 | `head_x` | The player's head from its default place, m, to the right; see [The player's head](#the-players-head) |
| 204 | f32 | `head_y` | Up, m |
| 208 | f32 | `head_z` | To the back, m |
| 212 | f32 | `head_forward_x` | Where the head looks, a direction in the same axes, any length: (0, 0, −1) looking ahead |
| 216 | f32 | `head_forward_y` | |
| 220 | f32 | `head_forward_z` | |
| 224 | f32 | `head_up_x` | Where the top of the head points, any length: (0, 1, 0) upright |
| 228 | f32 | `head_up_y` | |
| 232 | f32 | `head_up_z` | |
| 236 | i16 | `cab_left` | The cab's box, mm from the head's default place, which it holds: its left side along x, below 0 |
| 238 | i16 | `cab_right` | Its right side, above 0 |
| 240 | i16 | `cab_bottom` | Its floor along y, below 0 |
| 242 | i16 | `cab_top` | Its roof, above 0 |
| 244 | i16 | `cab_front` | Its front along z, below 0 |
| 246 | i16 | `cab_back` | Its back, above 0 |
| 248 | i8 | `cab_low_db` | How the cab colours a sound passing through it, as a three-band equalizer: the gain below the low crossover, dB, −80 to 10 |
| 249 | i8 | `cab_mid_db` | The gain between the two crossovers |
| 250 | i8 | `cab_high_db` | The gain above the high crossover |
| 251 | u8 | `cab_low_step` | The low crossover: 10 Hz × 2^(step/12), up to 22000 Hz; both crossovers fall 24 dB an octave |
| 252 | u8 | `cab_high_step` | The high crossover, above the low one |
| 253 | — | reserved | Write zero |
| 254 | u16 | `display_height_mm` | The display's physical height, mm, when its pixels are not square on it; 0 when they are |
| 256 | u16[4] | `display_safe_left`, `_top`, `_right`, `_bottom` | The safe area: px of CarPlay's picture at each edge that CarPlay keeps its controls out of; all 0 for none. See [Safe areas](#safe-areas) |
| 264 | — | reserved | For a second display; write zero |
| 288 | u16 | `display_safes_count` | How many safe areas the display's layouts have, 0 to 4 |
| 290 | u16[4][4] | `display_safes` | Each layout's safe area, as the four fields at 256 |
| 322 | — | reserved | For a second display; write zero |
| 356 | u8[4] | `display_docks` | The dock in each of `display_safes`: 0 auto, 2 driver side, 4 bottom |
| 360 | u16 | `display_fps` | The frames a second to ask the iPhone for, 30 to 60; 0 for ChairPlay's own **Frame rate** setting. See [The car's display](#the-cars-display) |
| 362 | i16[3] | `speaker_left` | The car's left speaker: x, y, and z, mm from the head's default place, in the head's axes |
| 368 | i16[3] | `speaker_right` | The car's right speaker, the same way |
| 374 | — | reserved | For a second pair of speakers; write zero |
| 386 | — | reserved | Write zero, up to byte 512 |

### Writing

For each update: make `seq` odd (an interlocked increment), write the fields, add one to `counter`, then make `seq` even again (a second interlocked increment), with a memory barrier after the first increment and before the second. Never write `seq` as part of copying a whole record. Update at your simulation or frame rate; ChairPlay reads the file 60 times a second while you send the controls, else at least 20 times a second.

ChairPlay does not map game coordinates. The app converts its own world into real latitude, longitude, and heading: a map projection, a track placed at a real place, a chosen starting point. ChairPlay takes position, heading, and speed as they come and does not know which game sent them.

### What ChairPlay reads

- A record with another `magic` or `version` is ignored.
- With bit 8, a record whose `speed` or `heading` is not a finite number, or whose `latitude` or `longitude` is not a finite number in range, is ignored whole. `heading` is taken modulo 360. Without bit 8 these four fields are not read, but for `speed` with bit 14: a record with bit 14 whose `speed` is not a finite number is ignored whole.
- `rpm` counts only with bit 0 and as a finite number; `gear` only with bit 1.
- `redline` counts only with bit 3 and when above 1000 and at most 20000; otherwise it is treated as not given.
- `throttle`, `brake`, and `steer_degrees` count only with their bits and as finite numbers. The pedals are held to 0 to 1; the wheel is taken as it is, past a full turn too.
- `top_speed` counts only with bit 7 and as a finite number above 0.
- `buttons` and the three steps count only with bit 9.
- The `counter` ChairPlay finds when it opens the file is the starting point: the app drives only once `counter` changes after that.

### Controls

With bit 9, the app works CarPlay as ChairPlay's keys do, whether or not GPS spoofing is on. Bind your game's own controls, a steering wheel's buttons, or a rotary encoder to them: nothing needs to be bound in ChairPlay, and no global shortcut is needed while the game has the keyboard.

| Bit | Value | Button | Acts |
|---:|---:|---|---|
| 0 | 1 | Left | Tilts the knob left while held |
| 1 | 2 | Right | Tilts the knob right while held |
| 2 | 4 | Up | Tilts the knob up while held |
| 3 | 8 | Down | Tilts the knob down while held |
| 4 | 16 | Select | Presses the knob while held: a long hold is CarPlay's long press |
| 5 | 32 | Back | Presses Back while held |
| 6 | 64 | Home | Presses Home while held |
| 7 | 128 | Mute | Mutes or unmutes ChairPlay as the bit turns on |
| 8 | 256 | Previous | Previous track as the bit turns on |
| 9 | 512 | Play/pause | Plays or pauses as the bit turns on |
| 10 | 1024 | Next | Next track as the bit turns on |
| 11 | 2048 | Answer | Answers a call as the bit turns on |
| 12 | 4096 | End call | Ends a call as the bit turns on |
| 13 | 8192 | Siri | Siri as the bit turns on |
| 14 | 16384 | CarPlay | Shows CarPlay on the car's display again (`screen` 0 in the status file) as the bit turns on, as a car's CarPlay button does |
| 15 | 32768 | Car | Shows the car's own screen (`screen` 1 in the status file) as the bit turns on, as a car's own button for its screen does |
| 16 | 65536 | App | Shows your app's own screen (`screen` 2 in the status file) as the bit turns on, while bit 21 of `flags` says it has one |

- Set a bit while the button is down and clear it when it is let go, every update. ChairPlay sees what is held at each read, so keep a bit set for at least 50 ms: a press shorter than one read can be missed.
- The steps are counters, not presses: on each step add one to the field (or take one), and keep the sum. ChairPlay turns the knob, zooms, or steps the volume by the difference since its last read, so no step is lost however fast an encoder turns. They wrap round as 32-bit integers.
- A mouse wheel over a picture of CarPlay goes in `wheel_notches`, a counter like the steps: add one for each notch down, take one for each notch up. ChairPlay turns the knob by it as it turns its own window's wheel, with the wheel settings of the **Input** page. Read in a record whose `size` is 192 or more.
- What the first record ChairPlay reads holds and counts is the starting point: nothing happens for it.
- With the app paused (bit 2) the controls still work: a game's menu is where they are wanted most.

### Pause

Set bit 2 in your menus, while the player chooses a car, and in replays, as if the car were switched off. When it is set, ChairPlay tells the iPhone to pause, whatever it says is playing, so a track still starting doesn't start in the menu; when the bit clears, ChairPlay tells it to play, if music played when the bit was set. Music the player starts meanwhile is left as it is. Calls and navigation prompts go on. With bit 8, the GPS car also stops (see below).

Set bit 16 while the car is switched on, if the player wants its music to start with it. When the bit turns on, ChairPlay tells the iPhone to play, once bit 2 is clear; music playing already goes on as it is. A bit already set in the first record ChairPlay reads isn't a turn on.
- When `counter` stops changing for 0.5 s, or **Receive from other apps** is turned off, ChairPlay lets go of what the app held; the next record is a starting point again.
- The knob the app holds is apart from the keys': letting go of one does not let go of the other.

### The car's display

With bit 10, the app sets the display CarPlay draws for: its picture's size, the display's physical width, from which the iPhone picks CarPlay's scale (its height follows the picture's aspect), the side the driver sits on, where CarPlay puts its dock, and whether its corners are rounded. ChairPlay takes them over its own **Display**, **Driver side**, **Dock**, and **Corners** settings, without changing those, until it restarts or a display value is saved on its CarPlay page; while the app gives the display, that page shows it with its fields held and a notice at its top. The driver side and the dock apply only while ChairPlay's **Dock** is Auto. CarPlay takes a new display only as it connects, so each change ends the running session and connects again, which takes a few seconds.

- Write the car's display as driving starts, not in menus or while the player looks through cars: each change reconnects CarPlay, a change of the driver side or the dock alone too.
- Keep writing it with every update: ChairPlay acts only on a change.
- The picture's width and height must be even and above 0, the width in millimetres above 0, the dock 0, 1, or 2, and every safe area must leave some of the picture; otherwise the display is ignored.
- ChairPlay reads `display_options` only in a record whose `size` is 144 or more. In an older record of 140 bytes, the driver side and the dock stay ChairPlay's own settings.
- Set bit 3 of `display_options` when the car's own CarPlay has rounded corners: the iPhone then rounds them, black beyond. Without it the app says nothing of the corners, and ChairPlay's **Corners** setting applies. On a screen with a safe area, CarPlay's corners are rounded either way: the iPhone ends a session offered both square corners and a safe area.
- Set bits 5–6 of `display_options` to the touchscreen the car has. With one that swipes, dragging `touch_x` and `touch_y` swipes in every app; with none, some apps, for example Waze, ignore swipes. With a touchscreen, CarPlay adds scroll buttons to its lists, and with none it leaves them out: that is CarPlay's own behavior. ChairPlay takes the value over its **Touchscreen** setting while the app gives the display. With 0, the setting applies.
- Set `display_height_mm` when the picture's pixels are not square on the car's screen, for example a game that stretches its texture over a screen of another shape. The iPhone draws for the millimetres' shape, so CarPlay looks right on that screen, and ChairPlay draws its own overlays and splash the same way. With 0, the height follows the picture's shape. Records from before this field left those bytes zero.
- Set `display_fps` when your game shows fewer frames than ChairPlay's **Frame rate** setting asks the iPhone for, for example 30: the iPhone then sends no frames you would drop. ChairPlay takes it over that setting while the app gives the display. With 0, or a value outside 30 to 60, the setting applies.

#### Safe areas

A safe area keeps CarPlay's controls out of the parts of the picture the car's screen covers, such as behind a round dial. ChairPlay takes it over its own **Insets** and **Outside safe area** settings while the app gives the display; all zero means none.

An app whose screen has several layouts of one picture size, such as the left and the right of a dial, gives them all, and CarPlay moves between them at once:

- Write every layout's safe area in `display_safes` and its dock in `display_docks`, the shown one among them, and their number in `display_safes_count`.
- To show another layout, change only `display_safe_left` to `display_safe_bottom` and the dock in `display_options`. Any other change of the display, or of the list, reconnects CarPlay.
- The driver side is one for the whole list. A dock at the left in one layout and at the right in another needs a reconnect.
- A **Dock** set in ChairPlay is every layout's.

### The car's theme

With bit 11, the app sets CarPlay's look: dark with bit 12, light without it, as a car's headlights do. ChairPlay takes it over its own **Theme** setting while that is System, without changing it, and sends each change to the iPhone at once, without reconnecting. A session that connects meanwhile starts with the app's theme.

- Keep the bits in every update while you set the theme, in menus and while paused too.
- ChairPlay's own **Theme** setting is in force again when a record comes without bit 11, when `counter` stops changing for 0.5 s, and when **Receive from other apps** is turned off.

### Touch

With bit 13, the app touches CarPlay's picture as a click in ChairPlay's window does, for example where the player's hand meets the car's screen. `touch_x` and `touch_y` say where, as fractions of the picture from its top-left corner, and `touch_down` says whether the finger is on the screen. A move while it is down is a drag.

- Keep the bit and the fields in every update while you touch, as for the buttons: ChairPlay sends only the changes, a press, a move, or a release.
- `touch_x` and `touch_y` must be finite numbers from 0 to 1; otherwise the touch is ignored, and the rest of the record stands.
- ChairPlay reads the touch only in a record whose `size` is 156 or more.
- The finger is lifted when a record comes without bit 13, when `counter` stops changing for 0.5 s, and when **Receive from other apps** is turned off. The touch works while the app is paused (bit 2) too.
- One finger at a time: a click in ChairPlay's window lifts the app's finger, and the app's next press or move lifts the window's.
- The status file's `width` and `height` show the picture's new size once the iPhone sends it.

### Input profile

With bit 15, the app names one of ChairPlay's input profiles in `profile`, for example the one made for its game. While the app sends it, ChairPlay's keys, gamepad, and wheel work by that profile's bindings, and act while another app has the focus, whatever **Global keyboard shortcuts** and **Global controllers** say. The Input page marks the profile held with a lock, and the player can still open and edit any other there.

- Keep the bit and the name in every update while the profile should hold, for example while the player sits in a car.
- The profile chosen on the Input page is in force again when a record comes without bit 15, when `counter` stops changing for 0.5 s, and when **Receive from other apps** is turned off.
- A name no profile has changes nothing; case doesn't count. A profile is a file, `input.<name>.properties` in ChairPlay's folder, holding only `key.*` lines as `input.properties` does; an app may put its own there if none is.
- ChairPlay reads the profile only in a record whose `size` is 172 or more.
- `profile_over` names a second profile held over the first, for example a game's cockpit cursor's while it is on: ChairPlay works by both, the second's binding winning where both bind one input, and the Input page shows the second. Read with bit 15 in a record whose `size` is 192 or more.
- With the Input page's **Limit another app's profile** on, as it is by default, the profile's bindings follow the car's screen: all of them while CarPlay shows there, a call or Siri too; only `key.car.screen` and `key.siri` while the car's own screen shows; none with bit 19, while the car is switched off or your app's window is not in front. The Input page locks the switch while the profile holds.

### Screen brightness

ChairPlay darkens the picture it shares as a texture, for a game's screen that the game draws too bright. The app keeps the value, for example one for each game, and ChairPlay holds it while the app runs; the **Brightness up** and **Brightness down** bindings change it there in steps of 5.

- Put the value in `brightness` and change `brightness_seq` whenever ChairPlay should take it: once as the app starts, and when the player changes it in the app. ChairPlay takes the value once for each `brightness_seq`, so its bindings' changes hold until the next one.
- ChairPlay gives the value it holds in the status file's `brightness`, for the app to keep.
- The API's `GET state` gives it too, in `controls.brightness`, as the bindings leave it: an app's own slider can follow it there. It is `null` while no app sends a brightness.
- The darkest it goes is `bridge.brightness.min` in ChairPlay's `settings.properties`, 30 % by default; a lower value is raised to it. The API's `GET settings` gives it, blank when the file leaves it at its default, for an app's own control to start at.
- Without a record, or in a record whose `size` is below 200, the picture is at 100 %.
- While your app's own screen shows, the bindings leave ChairPlay's brightness as it is and move `appBrightness` in the status file by one a step. Keep a brightness of your own for that screen, and change it by how far `appBrightness` moved since you last looked. A new `producerPid` starts it from zero.
- ChairPlay's window always shows the picture at full brightness.

### The player's head

With bits 17 and 20, the music follows the player's head, for headphones (**Binaural 3D**): CarPlay's music sounds as if from the car's two speakers, with the head's own filtering of a sound by its direction (HRTF, from MIT KEMAR's measurements, over their mean for all directions) and the far ear's delay. Turning, tilting, or moving the head moves the speakers round it. The head may also be the game's camera anywhere round the car, behind it or far off: send the camera's place and turn as the head's, and it hears the music from outside the cab as a head leaning out does. Siri, calls, and navigation prompts are not changed.

- The head's place is in the car's axes, from where the head sits by default: x to the right, y up, z to the back, in metres. Where it looks and where its top points are directions in the same axes, as a game's camera or sound listener gives them; for a turn given as angles, turn (0, 0, −1) and (0, 1, 0) by them.
- With bit 20, give where the car's left and right speakers are, in the same axes from the same place, but in mm. For example, a speaker in the driver's door of a left-hand drive car is at about (−450, −350, −650): 45 cm to the left, 35 cm below the head, and 65 cm ahead. Without the speakers the head changes nothing, and the music plays as sent.
- The rest is the head at its default place, looking ahead; send the head from there as the game moves it. Each ear always hears both speakers, the music out of the head, about as loud as it is sent; its loudest peaks are rounded rather than cut.
- Send bit 17 whenever you have the head: the player turns Binaural 3D, off by default, on and off in ChairPlay, with `audio.head` or its binding on the Input page, and each change shows over the shared picture as the volume does.
- With bit 18 too, the cab's box says where the cab ends: a head past any of its faces is in the street, and hears the music from one point of the box, where the straight way from the far speaker leaves it, through the cab's equalizer, and quieter the further out it goes: as one over the distance within 3 m of the box, then 3 dB for each doubling, so a camera following the car from afar still hears it. The change is made within 5 cm of the face, as a game's own sound changes when the player leans out. Without bit 18 the head is always inside.
- The head must be finite, within 1000 m of its default place, and both its directions longer than zero; the box must hold the default place, and its equalizer keep to its ranges; neither speaker may be in the head's default place. Otherwise each is ignored, and the rest of the record stands.
- ChairPlay reads the head only in a record whose `size` is 236 or more, the box only at 253 or more, and the speakers only at 374 or more.
- When a record comes without bit 17 or bit 20, or `counter` stops changing for 0.5 s, the music crossfades back to as sent.
- The head is heard after the sound already queued for the device: about 70 to 90 ms with **Playback mode** Standard, 160 to 230 ms with Buffered: choose Standard for music that follows the head closely.

### What ChairPlay does with the position

These hold with bit 8 and GPS spoofing on. Without either, the app's position moves nothing, and in drive mode the gamepad and keys drive the GPS car.

| Telemetry | GPS car |
|---|---|
| `counter` changed within the last 0.5 s, not paused | Follows it: the car is at the given position, heading, and speed. The gamepad and keys do not drive it |
| Paused, or `counter` unchanged for 0.5 s (stale) | Speed 0, the car stays where the last update put it |
| `counter` unchanged for 5 s (gone) | The app is treated as gone: the car stays where it is, its place is saved as the GPS start (`gps.start`, `gps.heading`), and in drive mode the gamepad and keys drive it again |
| `counter` never changed since ChairPlay opened the file | In drive mode the gamepad and keys drive the car |

- The pause flag counts at once, even without a new `counter`. To stop the car right away, set bit 2; to hand the car back, stop updating `counter` for 5 s.
- ChairPlay sends the car to the iPhone as it does in its own GPS simulation: its position, course, and speed, and with `gps.wheel.speed` on (the default) its wheel speed, all of one moment, `gps.carplay.rate` times a second over CarPlay (4 by default) and `gps.usb.rate` times over USB (10 by default).
- With **Receive from other apps** off, ChairPlay does not read the file and closes its handle.
- ChairPlay's log notes the `source` name when an app starts sending, and why the file did not open, if it did not.

### Gauges

With the gauges on (F10, or **Enabled** in **AltScreen > Gauges**), with or without drive mode or the GPS, ChairPlay shows the GPS car's speedometer and tachometer on the AltScreen. While an app drives, they show its speed, and its rpm and gear when given: rpm as is, also past the red line; the gear as R, N, D1, and so on, also past the GPS car's own gears. Without bit 1 the gear shows D1.

With `redline` given, the tachometer is red from it, with a dashed mark 500 rpm below, and its scale runs in thousands up to the next whole thousand at or above `redline` + 500 (7000 → 8, 7500 → 8, 7600 → 9). An update without bit 3 brings back the GPS car's own scale.

With `top_speed` given, the speedometer's numbers run on past its own end, by 40 km/h or 20 mph, up to the first at or above it (95 m/s, 342 km/h → 380); below the own end, the scale stops at that first number. An update without bit 7 brings back the GPS car's own scale.

The app's scales stay through a pause, stale telemetry, and the app gone, until the gamepad or keys first drive the car: from then on the gauges have the GPS car's own scales, and the app's come back with its next update.

With `throttle` and `brake` given, the gauges' pedal bars show them; with `steer_degrees` given and the gauges' wheel set to follow the steering, it turns by the angle the app gives. A value not given shows at rest.

An app with no place to give sets bit 14 instead of bit 8: the gauges then show its `speed`, and its rpm, gear, pedals, wheel, and scales as above, with GPS spoofing on or off, while the GPS car stays where it is. With GPS spoofing on, the car stands and the gamepad and keys do not drive it while the app sends. Paused, stale, or gone, the gauges show the GPS car again. With bit 8 set, bit 14 changes nothing.

### Volume with speed

With `audio.speed.volume` from 1 to 7 (0, off, by default), CarPlay's volume rises with the app's `speed`, sent with bit 8 or bit 14: evenly in decibels from standing to 180 km/h, by 2 dB there for each level, and never past the full volume. It follows the speed over 2 to 4 s, and goes back to the volume as set when the app stops sending. The volume ChairPlay shows does not move. An app can set it through the local API (`POST settings`).

## Examples

These snippets use [`bridge_layout.h`](../native/bridge/bridge_layout.h), whose struct definitions are:

```c
#define CPB_FILE_SIZE 256u       /* the status file */
#define CPB_TELEMETRY_SIZE 512u  /* the telemetry file */
#define CPB_STATUS_MAGIC 0x52425043u
#define CPB_TELEMETRY_MAGIC 0x54435043u
#define CPB_VERSION 1u
#define CPB_DXGI_FORMAT_B8G8R8A8_UNORM 87u

#define CPB_TELEMETRY_RPM 1u
#define CPB_TELEMETRY_GEAR 2u
#define CPB_TELEMETRY_PAUSED 4u
#define CPB_TELEMETRY_REDLINE 8u
#define CPB_TELEMETRY_THROTTLE 16u
#define CPB_TELEMETRY_BRAKE 32u
#define CPB_TELEMETRY_STEER 64u
#define CPB_TELEMETRY_TOP_SPEED 128u
#define CPB_TELEMETRY_POSITION 256u
#define CPB_TELEMETRY_CONTROLS 512u
#define CPB_TELEMETRY_DISPLAY 1024u
#define CPB_TELEMETRY_THEME 2048u
#define CPB_TELEMETRY_DARK 4096u
#define CPB_TELEMETRY_TOUCH 8192u
#define CPB_TELEMETRY_GAUGES 16384u
#define CPB_TELEMETRY_PROFILE 32768u

#define CPB_BUTTON_LEFT 1u
#define CPB_BUTTON_RIGHT 2u
#define CPB_BUTTON_UP 4u
#define CPB_BUTTON_DOWN 8u
#define CPB_BUTTON_SELECT 16u
#define CPB_BUTTON_BACK 32u
#define CPB_BUTTON_HOME 64u
#define CPB_BUTTON_MUTE 128u
#define CPB_BUTTON_PREVIOUS 256u
#define CPB_BUTTON_PLAY_PAUSE 512u
#define CPB_BUTTON_NEXT 1024u
#define CPB_BUTTON_ANSWER 2048u
#define CPB_BUTTON_END_CALL 4096u
#define CPB_BUTTON_SIRI 8192u
#define CPB_BUTTON_CARPLAY 16384u
#define CPB_BUTTON_CAR 32768u
#define CPB_BUTTON_APP 65536u

#define CPB_DISPLAY_RIGHT_HAND_DRIVE 1u
#define CPB_DISPLAY_DOCK_AUTO 0u
#define CPB_DISPLAY_DOCK_DRIVER 2u
#define CPB_DISPLAY_DOCK_BOTTOM 4u
#define CPB_DISPLAY_ROUNDED 8u
#define CPB_DISPLAY_SAFE_BLACK 16u
#define CPB_DISPLAY_TOUCH_SWIPE 32u
#define CPB_DISPLAY_TOUCH_TAP 64u
#define CPB_DISPLAY_TOUCH_NONE 96u

#define CPB_SCREEN_CARPLAY 0u
#define CPB_SCREEN_CAR 1u
#define CPB_SCREEN_APP 2u

struct cpb_status {
    uint32_t magic;             /*   0 */
    uint16_t version;           /*   4 */
    uint16_t size;              /*   6: 172 */
    uint32_t seq;               /*   8: odd while being written */
    uint32_t state;             /*  12: 0 none, 1 waiting, 2 flowing, 3 frozen */
    uint32_t generation;        /*  16 */
    uint32_t width;             /*  20 */
    uint32_t height;            /*  24 */
    int32_t safe_x;             /*  28 */
    int32_t safe_y;             /*  32 */
    int32_t safe_w;             /*  36 */
    int32_t safe_h;             /*  40 */
    uint32_t dxgi_format;       /*  44 */
    uint32_t adapter_luid_low;  /*  48 */
    int32_t adapter_luid_high;  /*  52 */
    uint64_t frame_counter;     /*  56 */
    uint32_t stream_fps;        /*  64 */
    uint32_t producer_pid;      /*  68 */
    char texture_name[64];      /*  72 */
    uint32_t screen;            /* 136: whose screen to show: 0 CarPlay's (the texture), 1 the car's own, 2 the app's */
    uint32_t ui_port;           /* 140: ChairPlay's local API, http://127.0.0.1:<ui_port>/api/ */
    char app_version[16];       /* 144: ChairPlay's version, X.Y.Z; empty for a development build */
    uint32_t brightness;        /* 160: the shared picture's brightness held, percent; 0 before one was taken */
    uint32_t signal;            /* 164: the phone's cellular signal: its bars plus one, 1 to 5; 0 not known */
    int32_t app_brightness;     /* 168: the brightness bindings' steps while the app's own screen showed, added up */
    uint8_t reserved[84];       /* 172 */
};

struct cpb_telemetry {
    uint32_t magic;             /*   0 */
    uint16_t version;           /*   4 */
    uint16_t size;              /*   6: 512 */
    uint32_t seq;               /*   8 */
    uint32_t counter;           /*  12 */
    uint32_t flags;             /*  16 */
    int32_t gear;               /*  20: -1 R, 0 N, 1... */
    double speed;               /*  24: m/s, negative = reverse */
    double heading;             /*  32: degrees clockwise from true north */
    double latitude;            /*  40 */
    double longitude;           /*  48 */
    float rpm;                  /*  56 */
    float redline;              /*  60: rpm where the red zone starts */
    char source[32];            /*  64 */
    float throttle;             /*  96: 0 released to 1 pressed */
    float brake;                /* 100: 0 released to 1 pressed */
    float steer_degrees;        /* 104: steering wheel angle, negative = left, past a turn too */
    float top_speed;            /* 108: m/s, the speedometer's scale */
    uint32_t buttons;           /* 112: CPB_BUTTON_* held now */
    int32_t knob_steps;         /* 116: the knob's turns so far, + forward */
    int32_t zoom_steps;         /* 120: the AltScreen map's zoom steps so far, + in */
    int32_t volume_steps;       /* 124: ChairPlay's volume steps so far, + up */
    uint32_t display_width;     /* 128: the car's display: CarPlay's picture width, px, even */
    uint32_t display_height;    /* 132: its height, px, even */
    uint32_t display_width_mm;  /* 136: the display's width, mm, for CarPlay's scale */
    uint32_t display_options;   /* 140: CPB_DISPLAY_RIGHT_HAND_DRIVE, one CPB_DISPLAY_DOCK_*, CPB_DISPLAY_ROUNDED, CPB_DISPLAY_SAFE_BLACK, one CPB_DISPLAY_TOUCH_* */
    float touch_x;              /* 144: the finger, 0 to 1 of CarPlay's picture from its left */
    float touch_y;              /* 148: 0 to 1 from its top */
    uint32_t touch_down;        /* 152: 1 while the finger is on the screen, 0 lifted */
    char profile[16];           /* 156: the input profile held while given (flag bit 15), ASCII, zero-ended */
    int32_t wheel_notches;      /* 172: a mouse wheel's notches over CarPlay so far, + down */
    char profile_over[16];      /* 176: a profile held over profile, its bindings first (bit 15) */
    uint32_t brightness;        /* 192: the shared picture's brightness, 1 to 100 percent */
    uint32_t brightness_seq;    /* 196: changed for ChairPlay to take brightness anew */
    float head_x;               /* 200: the player's head, m (flag bit 17) */
    float head_y;               /* 204 */
    float head_z;               /* 208 */
    float head_forward_x;       /* 212: where the head looks */
    float head_forward_y;       /* 216 */
    float head_forward_z;       /* 220 */
    float head_up_x;            /* 224: where its top points */
    float head_up_y;            /* 228 */
    float head_up_z;            /* 232 */
    int16_t cab_left;           /* 236: the cab's box, mm (flag bit 18) */
    int16_t cab_right;          /* 238 */
    int16_t cab_bottom;         /* 240 */
    int16_t cab_top;            /* 242 */
    int16_t cab_front;          /* 244 */
    int16_t cab_back;           /* 246 */
    int8_t cab_low_db;          /* 248: the cab's equalizer, dB */
    int8_t cab_mid_db;          /* 249 */
    int8_t cab_high_db;         /* 250 */
    uint8_t cab_low_step;       /* 251: 10 Hz * 2^(step/12) */
    uint8_t cab_high_step;      /* 252 */
    uint8_t reserved;           /* 253 */
    uint16_t display_height_mm; /* 254 */
    uint16_t display_safe_left; /* 256: px at each edge CarPlay keeps its controls out of */
    uint16_t display_safe_top;  /* 258 */
    uint16_t display_safe_right;  /* 260 */
    uint16_t display_safe_bottom; /* 262 */
    uint8_t reserved_display[24]; /* 264 */
    uint16_t display_safes_count; /* 288: 0 to 4 */
    uint16_t display_safes[4][4]; /* 290: each layout's safe area */
    uint16_t reserved_safes[17];  /* 322 */
    uint8_t display_docks[4];     /* 356: each layout's CPB_DISPLAY_DOCK_* */
    uint16_t display_fps;         /* 360: 30 to 60; 0: ChairPlay's setting */
    int16_t speaker_left[3];      /* 362: x, y and z of the car's speakers, mm (flag bit 20) */
    int16_t speaker_right[3];     /* 368 */
    int16_t reserved_speakers[6]; /* 374 */
    uint8_t reserved_tail[126];   /* 386 */
};
```

### Reading the status and opening the texture (C++)

```cpp
#include <windows.h>
#include <d3d11_1.h>
#include "bridge_layout.h"

// The status file's handle and view, both kept open; null until ChairPlay has made the file.
static HANDLE status_mapping;
static const volatile cpb_status* status_view;

static bool open_status() {
    if (status_view) return true;
    HANDLE mapping = OpenFileMappingW(FILE_MAP_READ, FALSE, L"Local\\ChairPlay.Bridge.v1");
    if (!mapping) return false;  // ChairPlay is not running: try again later
    status_view = (const volatile cpb_status*)MapViewOfFile(mapping, FILE_MAP_READ, 0, 0, CPB_FILE_SIZE);
    if (!status_view) {
        CloseHandle(mapping);
        return false;
    }
    // Keep the handle: the view alone does not keep the file's name, so a restarted ChairPlay would make a new file.
    status_mapping = mapping;
    return true;
}

// True when out holds a whole copy: seq was even and did not change while copying.
static bool read_status(cpb_status* out) {
    const volatile char* from = (const volatile char*)status_view;
    char* to = (char*)out;
    for (int attempt = 0; attempt < 4; attempt++) {
        uint32_t before = status_view->seq;
        MemoryBarrier();
        for (size_t i = 0; i < sizeof *out; i++) to[i] = from[i];
        MemoryBarrier();
        if ((before & 1) == 0 && status_view->seq == before) return true;
        YieldProcessor();
    }
    return false;
}

static bool process_running(DWORD pid) {
    HANDLE process = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid);
    if (!process) return false;
    DWORD code = 0;
    bool running = GetExitCodeProcess(process, &code) && code == STILL_ACTIVE;
    CloseHandle(process);
    return running;
}

static ID3D11Texture2D* picture;  // the open texture, or null
static uint32_t picture_generation, picture_pid;

// Once a frame: returns the texture to draw, or null to draw your own picture instead.
ID3D11Texture2D* chairplay_picture(ID3D11Device1* device, const LUID& adapter) {
    cpb_status s;
    if (!open_status() || !read_status(&s)) return picture;  // a torn read: keep what was shown
    bool shown = s.magic == CPB_STATUS_MAGIC && s.version == CPB_VERSION && (s.state == 2 || s.state == 3) &&
                 s.texture_name[0] != 0 && s.adapter_luid_low == adapter.LowPart &&
                 s.adapter_luid_high == adapter.HighPart && process_running(s.producer_pid);
    if (picture && (!shown || s.generation != picture_generation || s.producer_pid != picture_pid)) {
        picture->Release();
        picture = nullptr;
    }
    if (shown && !picture) {
        wchar_t name[64];
        s.texture_name[63] = 0;
        MultiByteToWideChar(CP_UTF8, 0, s.texture_name, -1, name, 64);
        if (SUCCEEDED(device->OpenSharedResourceByName(name, DXGI_SHARED_RESOURCE_READ,
                                                       __uuidof(ID3D11Texture2D), (void**)&picture))) {
            picture_generation = s.generation;
            picture_pid = s.producer_pid;
        }
    }
    return picture;
}
```

`adapter` is your device's adapter LUID: `IDXGIDevice::GetAdapter`, then `IDXGIAdapter::GetDesc`. Checking the process once a frame is cheap enough at a display's rate; an app that reads the status more often can check it less often.

### Writing telemetry (C)

```c
#include <windows.h>
#include <stddef.h>
#include <string.h>
#include "bridge_layout.h"

static volatile struct cpb_telemetry* telemetry;

/* Creates the file, or opens the one ChairPlay made. 1 when open. */
int telemetry_open(const char* source) {
    HANDLE mapping = CreateFileMappingW(INVALID_HANDLE_VALUE, NULL, PAGE_READWRITE, 0, CPB_TELEMETRY_SIZE,
                                        L"Local\\ChairPlay.Telemetry.v1");
    if (!mapping) return 0;
    telemetry = (volatile struct cpb_telemetry*)MapViewOfFile(mapping, FILE_MAP_WRITE, 0, 0, CPB_TELEMETRY_SIZE);
    if (!telemetry) {
        CloseHandle(mapping);
        return 0;
    }
    /* Keep the mapping handle for as long as the app writes; close it with the view. */
    InterlockedIncrement((volatile LONG*)&telemetry->seq);
    MemoryBarrier();
    telemetry->magic = CPB_TELEMETRY_MAGIC;
    telemetry->version = CPB_VERSION;
    telemetry->size = sizeof *telemetry;
    memset((char*)telemetry->source, 0, sizeof telemetry->source);
    strncpy((char*)telemetry->source, source, sizeof telemetry->source - 1);
    MemoryBarrier();
    InterlockedIncrement((volatile LONG*)&telemetry->seq);
    return 1;
}

/* One update: real-world position and heading in degrees, speed in m/s; rpm, gear, redline, the pedals (0 to 1), the
   steering wheel's angle in degrees, and the top speed in m/s as the game has them. */
void telemetry_write(double latitude, double longitude, double heading, double speed,
                     float rpm, int gear, float redline, float throttle, float brake, float steer_degrees,
                     float top_speed, int paused) {
    volatile struct cpb_telemetry* t = telemetry;
    InterlockedIncrement((volatile LONG*)&t->seq);  /* odd: being written */
    MemoryBarrier();
    t->latitude = latitude;
    t->longitude = longitude;
    t->heading = heading;
    t->speed = speed;
    t->rpm = rpm;
    t->gear = gear;
    t->redline = redline;
    t->throttle = throttle;
    t->brake = brake;
    t->steer_degrees = steer_degrees;
    t->top_speed = top_speed;
    t->flags = CPB_TELEMETRY_POSITION | CPB_TELEMETRY_RPM | CPB_TELEMETRY_GEAR | CPB_TELEMETRY_REDLINE |
               CPB_TELEMETRY_THROTTLE | CPB_TELEMETRY_BRAKE | CPB_TELEMETRY_STEER | CPB_TELEMETRY_TOP_SPEED |
               (paused ? CPB_TELEMETRY_PAUSED : 0);
    t->counter = t->counter + 1;
    MemoryBarrier();
    InterlockedIncrement((volatile LONG*)&t->seq);  /* even: whole */
}
```

Leave out a flag for a value the game does not have; ChairPlay then ignores that field.

## Local API

ChairPlay's settings page works the app through a small HTTP API, and another app on the same PC can use it too: `http://127.0.0.1:<uiPort>/api/<request>`. Read the port from the status file's `uiPort`; it is `ui.port` in the settings unless that port was taken.

- Only requests whose `Host` header names `127.0.0.1:<uiPort>` or `localhost:<uiPort>` are served; others get 403. With **ui.network** on, any client that reaches the port is served.
- A POST sends a JSON object with `Content-Type: application/json` (otherwise 415), of 64 KB at most.
- Answers are JSON: `{"ok": true}` or the data asked for on success, `{"error": "…"}` with 400 for a malformed request, 404 for an unknown name, and 409 for something that cannot be done now.

### Reading the state

| Request | Answer |
|---|---|
| `GET state` | The app's state as the settings page shows it. Among others: `phase` (`setup`, `idle`, `starting`, `calling`, `joining`, `active`, `retrying`), `screen` (`start`, `settings`, `carplay`), `error`, `windows` (`altscreen` and `controls`, each with `available` and `visible`), `gameDisplay`, `controls` (the volume, the [brightness](#screen-brightness), the AltScreen's content, `playing`, and `voiceListening`: the voice assistant listens), `reconnectPending`, and `restartPending` |
| `GET events` | Server-sent events: the same state as `data:` at once and again on every change, with a `: keep-alive` comment now and then |
| `GET settings` | `values`, the settings a page can change, by their keys in `settings.properties` (the Wi-Fi passphrase left out), and `applies`, when each takes effect: `now`, `reconnect`, or `restart` |
| `GET controls` | The key bindings of `input.properties`; 404 when there are none |

### Changing settings

`POST settings` with `{"changes": {"<key>": "<value>"}}`, every value a string, saves those keys as the settings page does. The answer is `saved`, the keys saved, and `applies`, when each takes effect; a value that is not valid gives 400 with `errors`, a message per key, and nothing is saved. `POST controls` does the same for `input.properties`.

### Connection and screens

| Request | Body | Does |
|---|---|---|
| `POST connect` | `{}` | Starts connecting, as **Connect** does; 409 with the reason when it cannot |
| `POST reconnect` | `{}` | Ends the session and connects again, as Ctrl+R does |
| `POST disconnect` | `{}` | Ends the session; none starts until `connect` |
| `POST screen` | `{"screen": "start" \| "settings" \| "carplay"}` | Shows that screen in the main window; 409 for CarPlay while no session runs. With `settings`, an optional `page` opens that page: `connection`, `carplay`, `altscreen`, `audio`, `keyboard` (Input), `gps`, `application`, or `about`. `keyboard#bindings` opens Input at the input profile and its bindings |
| `POST window` | `{"name": "main" \| "altscreen" \| "controls", "visible": true \| false}` | Shows or hides the AltScreen or the controls window. `main` brings the main window to the front, back from the taskbar or the system tray too; `"visible": false` leaves it as it is. 404 for a window that is off |
| `POST window-size` | `{"window": "main" \| "altscreen", "actual": true}` | Resizes the window to one screen pixel per picture pixel |
| `POST tray-host` | `{"client": "<name>", "held": true \| false}` | Keeps ChairPlay's windows in the calling app's system tray icon. While its lease holds and **Minimize to the system tray** is on (`window.tray`), each window still goes to the tray as it is minimized, but ChairPlay shows no icon of its own; `POST window` with `main` brings them back. Renew the lease at least every 2 s: once it runs out, ChairPlay's own icon is back within a second. `"held": false` ends it at once. `client`, 1 to 80 characters, names the calling app |
| `POST screenshot` | `{}` | Saves a screenshot of each screen in the `screenshots` folder |

### Controls

| Request | Body | Does |
|---|---|---|
| `POST control` | `{"action": "<input>", "down": true \| false}` | Presses or releases a button of the controls window, named as in `input.properties` without `key.` (`select`, `knob.left`, `back`, `volume.up`). Send `down: false` after `down: true`, as a key's release |
| `POST key` | `{"name": "Shift+F11", "phase": "press" \| "repeat" \| "release"}` | A key as ChairPlay's window gets it, named as `input.properties` writes keys; 404 when it does nothing |
| `POST volume` | `{"level": 0–100}` | Sets the app's volume in percent and unmutes it |
| `POST altscreen` | `{"content": "hud" \| "map" \| "map-card" \| "card"}` | Shows that content on the AltScreen; 409 when it cannot |

### GPS

| Request | Body | Does |
|---|---|---|
| `POST directions` | `{"latitude": 50.3447, "longitude": 6.9519}` | Opens the route to that place in the iPhone's default navigation app on CarPlay; the driver starts it with the app's own button. The route begins where the iPhone is: at your app's car while the telemetry gives its position (bit 8) and GPS spoofing is on, else at the iPhone's real place. 409 while no iPhone is connected |
| `POST gps-enabled` | `{"enabled": true \| false}` | Turns GPS spoofing on or off. The answer's `outcome` says what happened |
| `POST drive-mode` | `{"on": true \| false}` | Turns drive mode on or off; 409 while the GPS is off |
| `POST gps-drive` | `{"throttle": 0–1, "brake": 0–1, "steer": -1–1}` | Drives the GPS car as drive mode's pedals and wheel do; a missing value is at rest. 409 while the GPS is off |
| `POST track` | `{"action": "…"}` | Track playback: `open` (the Open dialog), `play`, `pause`, `stop`, `back-60`, `back-10`, `forward-10`, `forward-60`, or a speed: `speed-0.25`, `speed-0.5`, `speed-1`, `speed-2`, `speed-5`, `speed-10` |

### Other requests

The settings page's own requests are listed for completeness; their bodies may change with the page.

- `POST open` with `{"place": "…"}` opens a Windows settings page (`bluetooth`, `wifi`, `firewall`, `firewall-rules`, `location`), a ChairPlay folder (`logs`, `screenshots`, `mfi-folder`), or one of the project's web pages.
- `POST check-updates` looks for a newer release now.
- `POST pair-iphone` and `POST forget` pair the iPhone and forget it, as on the Connection page.
- `POST gps-method`, `usb-setup`, `firewall-rule`, `setup-check`, `support`, `demo`, `altscreen-frame`, `windows-location`, `keyboard-focus`, `input/capture`, `input/capture/cancel`, `open-in-browser`, `GET passphrase`, and `GET folder-sizes` belong to the settings page's controls.

## Starting ChairPlay minimized

ChairPlay's main window first shows the way its starter asks in the process' start-up information. An app that starts `ChairPlay.exe` minimized passes `STARTF_USESHOWWINDOW` with `SW_SHOWMINNOACTIVE` in `STARTUPINFOW` to `CreateProcessW` (or `SW_SHOWMINNOACTIVE` as `nShowCmd` to `ShellExecuteW`). From cmd, `start /min "" ChairPlay.exe` does the same, and so does **Run: Minimized** in a shortcut's properties. Pass no arguments: they replace ChairPlay's own. The AltScreen and the controls window show as usual. With **Minimize to the system tray** on (`window.tray`), the main window starts in the system tray, off the taskbar. A main window last closed maximized opens maximized. One last closed in full screen goes back to it once the window is restored.

## Compatibility

- While the interface is compatible, `version` stays 1 and the names keep `.v1`. A change that breaks readers or writers comes with a new version and new names.
- New fields are only appended, within the file's bytes, and `size` grows to cover them. Existing fields keep their offsets, types, and meaning.
- Readers ignore fields past what they know, and writers leave bytes they do not know as zero.
