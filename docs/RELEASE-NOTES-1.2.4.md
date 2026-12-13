# ChairPlay 1.2.4

This update adds input profiles: several sets of bindings on the Input page, one of which another app can switch to while it runs. It also lays the foundation for richer control of ChairPlay from other apps, and brings a few smaller changes and fixes.

## What's changed

- **Input profiles.** The Input page keeps several sets of bindings, chosen under **Bindings**, where they are copied, renamed, and deleted; the mouse and the other settings stay the same for all. Another app can switch to one of them while it runs, for example its own while you drive, and the one chosen comes back after.
- **Clear all** on the Keyboard page removes every key, gamepad, and wheel binding but the media keys.
- **Enter and Esc in other apps.** Enter and Esc always select and go back in ChairPlay's windows, whatever the bindings say. Elsewhere they are keys as any other, bound to nothing by default: bound to Select and Back on the Input page, they work CarPlay from another app with **Global keyboard shortcuts** on. Num Enter is a key of its own again, also bound to nothing.
- **Settings from another app.** Settings (F1) acts from another app as any other action, with **Global keyboard shortcuts** or **Global controllers** on.
- **Mouse buttons.** The right, middle, back, and forward buttons bind to actions on the Input page; back and forward work in other apps too with **Global keyboard shortcuts** on. The back button is Back's binding by default.
- **Back stays in CarPlay.** Back on the CarPlay home screen no longer opens the settings or the car's own screen, so pressing it again and again to leave a menu is safe; **Back button leaves CarPlay** under **Car button** on the CarPlay page brings the old way back.
- The input that switched **Global controllers** from any app is gone; the switch stays on the Input page. A line for it left in `input.properties`, or any other setting ChairPlay doesn't know, is ignored with a warning in the log instead of stopping the start.
- **Binaural 3D.** With headphones and an app that sends the player's head through ChairPlay's telemetry, the music plays from the car's door speakers round you as you turn and lean, and from outside the car when you lean out of its window or watch it from another camera, behind, above, or far off. Its binding on the Input page turns it on and off.
- **Cursor bindings.** An input profile binds **Cursor**, **Screen tap**, and **Move** (a gamepad's stick) for an app that shows a cursor over CarPlay's picture. While the cursor is on, its bindings work over the app's own profile.
- **On the shared picture.** The volume and the brightness show as a pill or a notch over the picture shared with another app for 2 s as they change; **Brightness up** and **Brightness down** bindings darken CarPlay there. It says Shutting down while ChairPlay closes, and the app can start the iPhone's music as its car is switched on.
- **Uninstall cleans up.** Uninstalling always deletes what ChairPlay makes again by itself: logs, caches, and the window's web profile. It asks only whether to delete settings, iPhone pairings, and MFi files.
- **Fixes.** Music from SoundCloud no longer stays silent at times. A car display from another app that arrives while CarPlay connects now sizes the CarPlay window too. Switching between the settings and CarPlay is instant, and their first opening no longer flashes false warnings.

## Install or update

Download **ChairPlay-1.2.4-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.4-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.4/CHANGELOG.md) · [Changes since v1.2.3](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.3...v1.2.4)
