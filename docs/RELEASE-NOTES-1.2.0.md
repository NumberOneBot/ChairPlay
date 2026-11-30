<!-- highlight: Gamepads and wheels work CarPlay, held buttons repeat -->
# ChairPlay 1.2.0

This update brings gamepads and wheels to the Input page: any of their buttons, hats, and axes can work CarPlay, in a game too with **Global controllers** on, and a held input repeats. F1 and the window and tray menus open the settings, ChairPlay's button can be left out of CarPlay, and another app can switch its car display to the car's own screen. Key bindings start over in `input.properties`. Fixes: ChairPlay no longer closes by itself while it shares the CarPlay picture, and the controls window no longer follows CarPlay's to another virtual desktop.

## What's changed

- **Car button switch.** With **Car button** off on the CarPlay page, CarPlay's home screen has no ChairPlay button, and Back there stays in CarPlay, as in cars without a button of their own. Applies at the next connection.
- **Gamepad and wheel bindings.** An action on the Input page takes up to five inputs: keys, and the buttons, triggers, and sticks of a gamepad or the buttons, hats, and axes of any joystick or wheel. An axis bound to a button acts past half its travel.
- **Global controllers.** With this switch on the Input page (off by default), gamepad and wheel inputs act while another app, such as a game, has the focus; the game still receives them. An input bound to it switches it from any app, and the choice is kept.
- **Held inputs repeat.** A held key, button, or axis repeats: the knob's tilts and Back press again, so the focus runs along a list, and Turn, the AltScreen zoom, and the volume step. Gamepad and wheel inputs repeat by **Controller delay** and **Controller rate** under **Held inputs** on the Input page; keys as Windows says.
- **Removing an input.** An input on the Input page shows a × in its corner on hover or focus, which removes it, as Delete and a right-click do.
- **Car screen and drive mode keys.** **Car screen** (no default key) switches a game's car display between CarPlay and the car's own screen. The Drive mode section has Throttle, Brake, Steer left, Steer right, and Steering, which replace the other bindings while drive mode is on.
- **A switch for the gauges.** **Enabled** in **AltScreen > Gauges**, or F10, turns them on and off. The gauges show apart from drive mode and the GPS, so another app's telemetry can fill them with the GPS off. Shift+F10 or the gamepad's View button sets their size. Drive mode moved to F2, and the gamepad drives the GPS car only in drive mode.
- **Modes in the title.** While drive mode is on, the AltScreen's title says so, or the main window's title while the AltScreen is off or hidden. While Global controllers is on, the main window's title says so.
- **Drive mode no longer shows the gauges.** They show while **AltScreen > Gauges > Enabled** is on (off by default), turned on with F10 or on that page.
- **F1 for the settings.** F1 opens the settings and goes back from them to CarPlay. The key can be changed on the Input page, and it never acts as a global shortcut.
- **Window and tray menus.** The CarPlay window's menu (its title bar icon) and the system tray icon's menu open the settings and show the controls and AltScreen windows. The tray icon's menu also has Exit.
- **Key bindings start over in input.properties.** Your key bindings are kept in `input.properties` now and start from the defaults; the old `controls.properties` is no longer read and can be deleted. Set your own keys again on the Input page.
- **Settings files list the defaults as comments.** `settings.properties` and `input.properties` describe every setting with its default as a comment; only the settings you change are lines of their own, so new defaults reach you with updates. Your settings are kept.
- **Car button for other apps.** Another app can show the car's own screen on its car display through the telemetry file, with a car button of its own (bit 15), as it shows CarPlay again with bit 14. See [Integrations](INTEGRATIONS.md).
- **Sharing the CarPlay picture no longer closes ChairPlay.** With **Publish as a shared texture** on for **CarPlay picture** on the Experiments page, ChairPlay could close by itself during a CarPlay session.
- **Updates close ChairPlay in the system tray.** With ChairPlay in the system tray, Setup and the uninstaller could not close it, so an update could not replace it. They now close it from the tray too, ending the CarPlay session as its own exit does.
- **Window places survive an abrupt end.** ChairPlay closed abruptly, or the PC losing power, while it saved its windows' places could leave `window.properties` damaged, losing window places and the volume. The file is now replaced in one step.
- **Num Enter works as Enter.** With **Global keyboard shortcuts** on, Num Enter pressed in another app also pressed Select in CarPlay. It now always selects in ChairPlay's windows and never acts as a global shortcut, as Enter.
- **The controls window stays on its own virtual desktop.** Since 1.1.4, moving the controls window to another virtual desktop moved CarPlay's window with it. The controls window has its own taskbar button again, as before 1.1.4.
- **No white strips at the smallest size.** Shrinking CarPlay's window to its smallest size, or growing it from there, no longer flashes white strips along its bottom and right edges.

## Install or update

Download **ChairPlay-1.2.0-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.0-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.0/CHANGELOG.md) · [Changes since v1.1.4](https://github.com/NumberOneBot/ChairPlay/compare/v1.1.4...v1.2.0)
