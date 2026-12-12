# Volume and brightness on game screens: design (2026-12-12)

## Intent

A game's cab screen shows CarPlay through the shared texture ChairPlay fills (and Bridge's preview shows the same).
The player changing ChairPlay's volume or the screen's brightness sees it there, Apple's way: a black pill with a white
bar. Brightness moves from the game's hook into ChairPlay, and gets ChairPlay bindings.

## Goals

- A pill over CarPlay in the shared texture when ChairPlay's volume or the brightness steps: black, opaque, a white bar
  for the value, the icon on its left (Lucide's volume-2 and sun). On at the step, off 2 s after the last; no fade.
- ChairPlay darkens the shared texture by the brightness, 50 to 100 %.
- Bindings Brightness up and Brightness down (5 % a step), empty by default.
- An option on the Integrations page, on by default: show volume and brightness on game screens.

## Non-goals

- Nothing in ChairPlay's own CarPlay window: no pill, no darkening.
- No fade, no animation.

## Approaches

1. Bridge owns the value and ChairPlay asks it by steps: one owner, but a round trip per press. Rejected by the owner.
2. ChairPlay owns the value per game: Bridge only shows it. Rejected: Bridge already keeps it per game.
3. **Chosen (owner):** Bridge keeps the last value per game and sets it on ChairPlay once as the game connects (and
   again whenever its slider moves); ChairPlay holds it for the session, its bindings change it at once, and it tells
   Bridge the value it holds, which Bridge saves for the game and shows on its slider. No value saved: ETS2 80 %, any
   other game 100 %. No game: 100 %.

## How (as decided)

- **Telemetry (app to ChairPlay):** `brightness` (percent) at 224 and `brightness_seq` at 228, records of 232 bytes;
  ChairPlay takes the value each time the sequence changes (the first record of a connection included).
- **Status file (ChairPlay to Bridge):** the brightness in force, percent, at 160 (the reserved area).
- **Bridge:** sends its saved value with a new sequence as a game connects and as its slider moves; saves the value
  the status file says, for the game, when it differs; its default for ETS2 is 80 %.
- **Hook:** draws the picture at full brightness; ChairPlay's texture is already darkened.
- **Pill:** drawn by ChairPlay into the shared texture's picture. At 480 lines (scaled by the picture's height): 220 x 46,
  16 px from the top, centred, `#000`; the bar 9 px, its track white at 28 %; the icon 23 px, stroke 2.6. Mock:
  `desktop-docs/mockups/osd-pills/index.html`.
- **Frames:** the iPhone sends none while its screen is still, so ChairPlay keeps the last picture and publishes it again
  when the pill comes or goes or the brightness changes.

## Left to the builder

- The pill's icons as image resources rendered from Lucide's SVGs (license already shipped), drawn scaled with bilinear
  filtering on premultiplied alpha.
- Where the darkening and the pill are applied: in `chairplay_bridge.dll`'s publish (C++, a copy of the picture per
  frame), so the decoder's thread and the JVM do no per-pixel work.
- The bindings' group on the Input page: ChairPlay's.
