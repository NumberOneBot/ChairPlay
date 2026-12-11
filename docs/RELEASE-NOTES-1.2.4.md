# ChairPlay 1.2.4

This update adds input profiles and a way to clear every binding at once, lets Enter, Esc, and Settings work CarPlay from a game, and makes uninstalling leave no logs or caches behind.

## What's changed

- **Input profiles.** The Input page keeps several sets of bindings, chosen under **Bindings**, where they are copied, renamed, and deleted; the mouse and the other settings stay the same for all. Another app can switch to one of them while it runs, for example a game's while you drive, and the one chosen comes back after.
- **Clear all** on the Keyboard page removes every key, gamepad, and wheel binding but the media keys.
- **Enter and Esc in games.** Enter and Esc always select and go back in ChairPlay's windows, whatever the bindings say. Elsewhere they are keys as any other, bound to nothing by default: bound to Select and Back on the Input page, they work CarPlay from a game with **Global keyboard shortcuts** on. Num Enter is a key of its own again, also bound to nothing.
- **Settings from a game.** Settings (F1) acts from another app as any other action, with **Global keyboard shortcuts** or **Global controllers** on.
- The input that switched **Global controllers** from any app is gone; the switch stays on the Input page. A line for it left in `input.properties`, or any other setting ChairPlay doesn't know, is ignored with a warning in the log instead of stopping the start.
- **Uninstall cleans up.** Uninstalling always deletes what ChairPlay makes again by itself: logs, caches, and the window's web profile. It asks only whether to delete settings, iPhone pairings, and MFi files.

## Install or update

Download **ChairPlay-1.2.4-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.4-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.4/CHANGELOG.md) · [Changes since v1.2.3](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.3...v1.2.4)
