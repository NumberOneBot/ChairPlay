# Changelog

New features and fixed bugs in ChairPlay.

## 1.2.9 - 2027-01-02

### Added

- Another app can open a route on CarPlay: `POST directions` takes the destination's latitude and longitude, and the iPhone's navigation app shows the routes to it.
- Another app can add a screen of its own to the car's display: the **Car screen** input then goes round CarPlay, that screen, and the car's own, and the **Brightness up** and **Brightness down** inputs change what shows now.

### Changed

- The Input page opens and edits any profile while another app holds one.

### Fixed

- The HUD shows song titles, streets, and callers in Chinese, Japanese, Korean, Arabic, and Hebrew. Before, it drew an empty box for each letter.

## 1.2.8 - 2026-12-30

### Changed

- The log now records at its default level how ChairPlay closes, step by step, and a start that ends because ChairPlay is already running.

### Fixed

- A window left maximized shows at the next start. Before, ChairPlay started with its window hidden, and one more start said that ChairPlay is already running ([#23](https://github.com/NumberOneBot/ChairPlay/issues/23)).
- An error that closes ChairPlay's windows now shows a message with its reason and the log's name, and ends ChairPlay. Before, it kept running with no window, and the next start said that ChairPlay is already running.
- ChairPlay no longer closes when another app changes its screen while `settings.properties` has a value ChairPlay cannot use, such as `display.fps=90`. The last screen stays, and the log says which value is wrong.
- When another app's screen changes only in its height in millimeters, the iPhone is told the new height. Before, it kept the old one.
- When another app's screen has pixels that are not square, the CarPlay window shows the picture in its right shape, as that screen does. Before, it was stretched or squeezed.
- When `settings.properties` cannot be read after a save, the log says why. Before, the saved setting did not take effect and nothing said so.

## 1.2.7 - 2026-12-29

### Added

- The CarPlay and AltScreen windows remember full screen: a window in full screen as ChairPlay closes opens in it at the next start.
- **Show iPhone signal in the title** on the Application page, off by default: the iPhone's cellular signal in the CarPlay window's title, in bars out of four.
- Another app can open a page of the settings: `POST screen` takes the page's name.
- The status file for other apps has the phone's cellular signal (`signal`).
- Another app can say in its telemetry what the car's touchscreen can do: swipe, only tap, or none. The CarPlay page shows it in **Touchscreen**, which is off while that app sends it.
- Another app can give its screen's frame rate in its telemetry, for example 30, and ChairPlay asks the iPhone for that many frames. The CarPlay page shows it in **Frame rate**, which is off while that app sends it.

### Changed

- CarPlay is told of a touchscreen that swipes by default, so swipes work in apps that ignored them, such as Waze. CarPlay then shows scroll buttons in its lists; choose **None** in **Touchscreen** on the CarPlay page to leave them out.
- The CarPlay window stays in full screen while it connects, over the settings, and when the iPhone disconnects. Only **F** takes it out.
- With Num Lock off, the number pad's digits and decimal point no longer act as global shortcuts: another app then gets them as arrows, Home, or Insert.
- The brightness of the picture shared with another app goes down to 30% by default, not 50% (`bridge.brightness.min`).
- **Loudness** boosts the treble by up to 10 dB, not 12. The bass keeps its 12 dB.
- **Binaural 3D**: an app that sends the player's head now sends the places of the car's speakers too. Without them the music plays as plain stereo.
- **Binaural 3D**: from outside the car, the music comes from where it leaves the car on its way from the far door, not from the car's nearest point.

## 1.2.6 - 2026-12-24

### Added

- Another app can give its screen's safe area in its telemetry, and whether CarPlay draws its wallpaper or black outside it. The CarPlay page shows them in **Insets** and **Outside safe area**, which are off while that app sends them.
- An app whose screen has several layouts of one size gives the safe area and the dock of each, and CarPlay moves between them at once, without a reconnect.
- **Keep the picture's shape** on the Application page, on by default. When off, each side of the CarPlay window resizes on its own, with black around the picture. The setting (`window.keep.aspect`) no longer changes the AltScreen, which always keeps its picture's shape.
- **Loudness** on the Audio page, off by default: boosts the music's bass, or its bass and treble, as the volume goes down below 80%, by up to 12 dB.
- CarPlay's volume can rise with the car's speed while another app sends its telemetry, for music, prompts, calls, and Siri alike. **Volume with speed** under **Demos** on the Application page (`audio.speed.volume`) sets it from off, the default, to 7, each level 2 dB more at 180 km/h, and **Car speed** there tries it without another app.
- **Close to the system tray** on the Application page, off by default: the CarPlay window's close button takes all windows to the system tray, and CarPlay keeps running. **Exit** in the icon's menu closes ChairPlay. It needs **Minimize to the system tray**.

### Changed

- **Binaural 3D** (`audio.head`) is off by default.
- A choice that is off shows its value, dimmed. **Driver side** and **Corners** show what another app set while it controls them.

### Fixed

- With a safe area set and **Corners** on **Square**, the iPhone connects again instead of ending every connection at once. CarPlay keeps its rounded corners while a safe area is set.
- On an AltScreen more than about 3.3 times as wide as high, such as 1920 × 480, the virtual car's gauges show, and small gauges no longer leave the controls window gray with "The app is not answering".
- ChairPlay started a second time while it runs no longer makes the first one close with an error, and no longer takes over the picture shared with another app, which then stayed without it until ChairPlay restarted. The message no longer says that the running copy is in another folder.
- With USB GPS, a session lost while the iPhone stays plugged in starts again by itself: the iPhone's own apps, such as Compass, no longer stop getting the car's place until the cable comes out and back in.
- On another app's upright screen, the volume and brightness bars and the splash are sized by its width and no longer take most of it.
- The picture shared with another app no longer shows a light line along its right edge when its width isn't a multiple of 8 px.

## 1.2.5 - 2026-12-21

### Added

- **Maps**, **Media**, and **Phone** in the controls window's first row and on the Input page, as a car's NAV, MEDIA, and PHONE keys: CarPlay opens its navigation app, Now Playing, and the Phone app.
- **Limit another app's profile** on the Input page, on by default: while another app holds an input profile, its bindings follow the car's screen. All of them work while CarPlay shows there, during a call or Siri too; only **Car screen** and **Siri** while the car's own screen shows; none while the app says the car is switched off or its window is not in front (bit 19 of its telemetry). While the keys are limited, a lock shows after the profile's name on the Input page and in the window's title. The switch is locked while the profile holds; see [Integrations](docs/INTEGRATIONS.md#input-profile).
- The Siri key in the controls window lights blue while Siri listens.
- Another app can keep ChairPlay's windows in its own system tray icon through the local API (`POST tray-host`). While it does, ChairPlay shows no icon of its own; see [Integrations](docs/INTEGRATIONS.md#connection-and-screens).
- An app whose screen's pixels aren't square sends the screen's height in millimetres in its telemetry (`display_height_mm`). The iPhone then draws CarPlay for that shape, and the volume and brightness bars and the splash are drawn to match; see [Integrations](docs/INTEGRATIONS.md#the-cars-display).
- The local API's `GET state` gives the screen brightness ChairPlay last set, in `controls.brightness`, so an app's own slider can follow it; see [Integrations](docs/INTEGRATIONS.md#screen-brightness).

### Changed

- Drive mode is on F5 by default, and F2 shows or hides the controls window. Bindings of your own stay as they are.
- The car button's icon on the CarPlay home screen is a light armchair on dark, which reads in CarPlay's light and dark themes alike. It comes with the app, and each update puts it over `carplay-icon.png`: an image of your own keeps under another name, set in `car.icon`.
- With **Minimize to the system tray** on, each window goes to the tray alone as it is minimized: minimizing CarPlay's window no longer takes the AltScreen and the controls there with it.
- The first time ChairPlay shows a new version, it tells chairplay.app its own version and the new one, and the update's download links go through chairplay.app, which counts the click. No IP address or cookie is kept; see the [privacy page](https://chairplay.app/privacy/).
- A release's log keeps Windows' and WebView2's versions, the settings window's start, and each CarPlay session's start and end, so a log attached to a problem report says more.

### Fixed

- With USB GPS, the map's arrow in CarPlay turns with the car's course instead of the iPhone's compass.
- With Binaural 3D on, music no longer skips as a track starts, after a pause, or after a seek.
- The Controls and AltScreen keys, and their buttons in the settings window, bring back a minimized window at the first press instead of hiding it.
- Saving, copying, renaming, or deleting a profile on the Input page no longer drops another app's profile while its cursor is on.
- When ChairPlay answers the settings window with an error, the waiting screen offers the logs folder instead of breaking.

- Turning the app's volume no longer clicks on loud music: the level now glides to the new one over a few milliseconds.
- Play, pause, a seek, and a new track no longer click: music rises from silence over its first 10 ms and fades out over 20 ms where it stops.
- A track or station chosen just before another app paused no longer starts playing in its menu: the pause now goes to the iPhone as a pause command, whatever it says is playing.
- A reconnect no longer brings CarPlay back onto another app's car display while that display shows the car's own screen.

## 1.2.4 - 2026-12-15

### Added

- **Clear all** on the Keyboard page removes every key, gamepad, and wheel binding but the media keys.
- **Input profiles**: sets of bindings, chosen under **Bindings** on the Input page, where they are copied, renamed, and deleted. Default's bindings stay in `input.properties`, every other profile's are in `input.<name>.properties`. Their names take up to 15 Latin letters, digits, spaces, hyphens, and underscores. Another app can hold one while it runs through its telemetry, with both global switches acting as on; see [Integrations](docs/INTEGRATIONS.md#input-profile).
- **AltScreen window** and **Controls window** bindings on the Input page show or hide those windows.
- The CarPlay window's title names the input profile in force when it isn't Default, and the window's and the tray icon's menus show each item's key.
- **Always on top** for the controls window, in the Windows group of the Application page.
- An app can send a mouse wheel's notches over a picture of CarPlay through its telemetry (`wheel_notches`), and ChairPlay turns the knob by them with the Input page's wheel settings; see [Integrations](docs/INTEGRATIONS.md#controls).

- The mouse's right, middle, back, and forward buttons bind to actions on the Input page, as keys do, in ChairPlay's windows, and the back and forward buttons in other apps too with **Global keyboard shortcuts** on.
- **Cursor** bindings for an app that shows a cursor over CarPlay's picture: a profile that binds **Cursor** also binds **Screen tap** and **Move** (a gamepad's stick whole). While the cursor is on it works over the app's profile, its own bindings first; an app names such a profile in its telemetry's `profile_over`.
- The volume and the brightness show as a bar over the picture shared with another app for 2 s after they change, as a pill or a notch on its top edge (**Overlay indicators** under **Integrations**).
- The picture shared with another app says Shutting down while ChairPlay closes, instead of going to the car's own screen at once.
- An app can start the iPhone's music as its car is switched on, through its telemetry (bit 16); see [Integrations](docs/INTEGRATIONS.md#pause).
- **Brightness up** and **Brightness down** bindings: ChairPlay darkens the picture it shares with another app, at the brightness that app keeps for it; see [Integrations](docs/INTEGRATIONS.md#screen-brightness).
- **Binaural 3D** audio for headphones: with an app that sends the player's head through its telemetry, the music sounds from the car's door speakers round the player as the head turns and leans, and from outside the car when it leans out of the window or the app sends another camera, behind the car, above it, or far off. Its binding on the Input page turns it on and off, shown over the shared picture as the volume is; see [Integrations](docs/INTEGRATIONS.md#the-players-head).

### Changed

- The mouse's back button is Back's binding by default instead of a fixed Esc, so it can be bound elsewhere.
- Uninstalling always deletes what ChairPlay makes again by itself: logs, caches, and the window's web profile. It asks only whether to delete settings, iPhone pairings, and MFi files.
- Enter and Esc always select and go back in ChairPlay's windows, whatever the bindings say. Elsewhere they are keys as any other, bound to nothing by default: bound to Select and Back, they work CarPlay from another app with **Global keyboard shortcuts** on.
- Num Enter is a key of its own again, bound to nothing by default.
- Back on the CarPlay home screen stays in CarPlay, so pressing it again and again to leave a menu no longer opens the settings or the car's own screen; **Back button leaves CarPlay** under **Car button** on the CarPlay page brings the old way back. The car button works as before.
- Settings (F1) acts from another app as any other action, with **Global keyboard shortcuts** or **Global controllers** on.
- A setting ChairPlay doesn't know in `input.properties` is ignored, with a warning in the log, instead of stopping the start.
- Switching between the settings and CarPlay is instant, without the fade.

### Removed

- The input that switched **Global controllers** from any app (`key.global.joysticks`). The switch stays on the Input page.
- The held inputs' repeat fields on the Input page. Their four settings stay in `input.properties`.

### Fixed

- Music from SoundCloud stayed silent at times: ChairPlay turned its stream down when the app marked it as spoken audio.
- A car display from another app that arrived while CarPlay was connecting reached the iPhone, but the CarPlay window and its title kept the Display page's size.
- The settings' first opening flashed false warnings or the waiting screen for a moment.
- ChairPlay's windows flashed a wrong ground as they opened.

## 1.2.3 - 2026-12-10

### Added

- **iPhone messages** (SMS and iMessage) show as Windows notifications while the iPhone is connected over Bluetooth, with CarPlay running or not. Allow them once on the iPhone: Settings › Bluetooth, the info button next to this PC; if the switch isn't there, turn the iPhone's Bluetooth off and on while ChairPlay runs. Messages that arrive while ChairPlay is closed aren't shown later. **Show iPhone notifications** on the Application page turns them off, and **Flash taskbar › On a notification** makes them flash the CarPlay window's taskbar button for a few seconds.
- **iPhone notifications** from other apps show the same way where the iPhone has a Bluetooth LE connection to the PC. One delivered quietly on the iPhone goes to the notification center without popping up.
- The iPhone's track, artist, album, and cover show in Windows' media panel while CarPlay plays: over the volume flyout, in quick settings, and on the lock screen. Its previous, play/pause, and next buttons control CarPlay.
- **Show iPhone battery in the title** on the Application page puts the iPhone's charge in the CarPlay window's title while CarPlay runs, with a bolt on the charger.
- While CarPlay connects again, the CarPlay picture shared with other apps shows ChairPlay's icon and Connecting on black, for up to 30 s, instead of the last session's picture.
- While another app gives the car's display, the CarPlay page shows its size, with its own display fields held and a notice at its top until the app stops giving it. The app can also ask for rounded corners, which apply over **Corners** as its driver side and dock do. A value saved on the page after that puts ChairPlay's own settings in force again. See [Integrations](docs/INTEGRATIONS.md).
- Another app can bring ChairPlay's main window to the front through ChairPlay's local API, from the taskbar or the system tray too. The local API is now described in [Integrations](docs/INTEGRATIONS.md#local-api).

### Changed

- **Forget** on the Connection page also removes the iPhone's pairing in Windows. To pair again, forget this PC on the iPhone too, in Settings › Bluetooth and in Settings › General › CarPlay.
- **Bring to front › On a notification** follows the iPhone's messages and notifications instead of the notification's sound, and no longer reacts to Siri.
- Fluent is the default skin, with the System theme, which follows Windows' light or dark mode. A skin chosen before stays.
- Another app's driver side and dock apply only while **Dock** on the CarPlay page is Auto, and its theme only while **Theme** on the CarPlay page is System.
- ChairPlay closes in about a second instead of some 8: it no longer waits until its network announcement has said goodbye several times.

### Fixed

- After Windows woke from sleep, the CarPlay window could draw in wrong colors until ChairPlay restarted.
- Minimizing or restoring a ChairPlay window tore its title bar from the page under it for a moment. The windows now skip Windows' animation.
- Gamepad and wheel inputs could act on CarPlay while another app was in front, as if **Global controllers** were on, when ChairPlay had started behind it.

[Release notes](docs/RELEASE-NOTES-1.2.3.md) · [Changes since v1.2.2](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.2...v1.2.3)

## 1.2.2 - 2026-12-05

### Added

- **Prompts and alerts** on the Audio page: how loud notification sounds, navigation prompts, and screen taps play, in percent of the app's volume. The iPhone sends all three on one stream, so the slider sets them together.
- Another app can fill the gauges with speed, rpm, gear, and pedals without a position, through the telemetry file with bit 14. The GPS car stays where it is, and the gauges show with the GPS on or off. See [Integrations](docs/INTEGRATIONS.md).
- The controls window lights a button while its key, gamepad button, or wheel button is held, so you can see what each input does.

### Fixed

- The CarPlay window stayed black under a light theme: its title bar and its ground until the settings drew. While the settings show, both now take the page's light color with Classic's White, Fluent's Light, and Fluent's System while Windows is light; over CarPlay the title bar stays black. The screen shown while ChairPlay connects on its own follows the theme too.

[Release notes](docs/RELEASE-NOTES-1.2.2.md) · [Changes since v1.2.1](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.1...v1.2.2)

## 1.2.1 - 2026-12-01

### Added

- Each incoming call leaves one notification in Windows' notification center, with the caller's name and number: incoming, then answered, missed, or declined. It pops up on screen, with **Answer** and **Decline**, only while the CarPlay window isn't in front and **Bring to front on a call** is off.
- While the iPhone ducks the music to speak (a navigation prompt), the CarPlay window's taskbar button flashes.
- Experimental: a notification's sound, or Siri reading a message out, flashes the taskbar button meanwhile, and **Bring to front on a notification** brings the window to the front. ChairPlay tells a notification by its sound or by Siri alone, which CarPlay gives with its message announcements on (in CarPlay, Settings > Announce Messages).
- **Skin** on the Application page: Classic, ChairPlay's look in its six themes, or Fluent, Windows 11's look, light, dark, or following Windows' app mode with System. The controls window stays dark in both.
- **Accent** on the Application page: eight colors for chosen items and switches in the settings and the controls window.

[Release notes](docs/RELEASE-NOTES-1.2.1.md) · [Changes since v1.2.0](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.0...v1.2.1)

## 1.2.0 - 2026-12-01

### Added

- Another app can show the car's own screen on its car display through the telemetry file, with a car button of its own (bit 15), as it shows CarPlay again with bit 14. See [Integrations](docs/INTEGRATIONS.md).
- **Car button** on the CarPlay page: turned off, CarPlay's home screen has no ChairPlay button, and Back there stays in CarPlay, as in cars without a button of their own. Applies at the next connection.
- An action on the Input page takes up to five inputs: keys, and the buttons, triggers, and sticks of a gamepad or the buttons, hats, and axes of any joystick or wheel. An axis bound to a button acts past half its travel.
- **Global controllers** on the Input page (off by default): gamepad and wheel inputs act while another app, such as a game, has the focus, and the game still receives them. An input bound to it switches it from any app, and the choice is kept.
- A held key, button, or axis repeats: the knob's tilts press again, so the focus runs along a list, and Turn, the AltScreen zoom, and the volume step. Gamepad and wheel inputs repeat by **Controller delay** and **Controller rate** under **Held inputs** on the Input page; keys as Windows says.
- An input on the Input page shows a × in its corner on hover or focus, which removes it, as Delete and a right-click do.
- **Car screen** key (no default) and the Drive mode section on the Input page: Throttle, Brake, Steer left, Steer right, and Steering, which replace the other bindings while drive mode is on. Car screen switches a game's car display between CarPlay and the car's own screen.
- The gauges have a switch of their own, **Enabled** in **AltScreen > Gauges** (off by default; F10 turns it on and off): they show apart from drive mode and the GPS, so another app's telemetry can fill them with the GPS off. Shift+F10 or the gamepad's View button sets their size.
- While drive mode is on, the AltScreen's title says **drive mode**, or the main window's title while the AltScreen is off or hidden. While Global controllers is on, the main window's title says **global controllers**.
- F1 opens the settings, and goes back from them to CarPlay. The key can be changed on the Input page, and it never acts as a global shortcut.
- The CarPlay window's menu (its title bar icon) and the system tray icon's menu open the settings and show the controls and AltScreen windows. The tray icon's menu also has Exit.

### Changed

- Drive mode is on F2, and F10 shows or hides the gauges. The gamepad's triggers and stick drive the GPS car only in drive mode, not whenever the GPS is on.
- Drive mode no longer shows the gauges: they show while **AltScreen > Gauges > Enabled** is on (off by default), turned on with F10 or on that page.
- Key bindings are kept in `input.properties` and start from the defaults: the old `controls.properties` is no longer read and can be deleted.
- `settings.properties` and `input.properties` list every setting with its default as a comment; only the settings you change are lines of their own, so new defaults reach you with updates.

### Fixed

- With **Publish as a shared texture** on for **CarPlay picture** on the Experiments page, ChairPlay could close by itself during a CarPlay session.
- Since 1.1.4, moving the controls window to another virtual desktop moved CarPlay's window with it. The controls window is a window of its own again, with its own taskbar button, as before 1.1.4.
- With ChairPlay in the system tray, Setup and the uninstaller could not close it, so an update could not replace it. They now close it from the tray too, ending the CarPlay session as its own exit does.
- ChairPlay closed abruptly, or the PC losing power, while it saved its windows' places could leave `window.properties` damaged, so window places, the volume, and the like were lost. The file is now replaced in one step.
- With **Global keyboard shortcuts** on, Num Enter pressed in another app also pressed Select in CarPlay. Num Enter now works as Enter: it always selects in ChairPlay's windows and never acts as a global shortcut.
- Shrinking CarPlay's window to its smallest size, or growing it from there, flashed white strips along its bottom and right edges.

[Release notes](docs/RELEASE-NOTES-1.2.0.md) · [Changes since v1.1.4](https://github.com/NumberOneBot/ChairPlay/compare/v1.1.4...v1.2.0)

## 1.1.4 - 2026-11-26

### Added

- **Minimize to the system tray** on the Application page: minimizing CarPlay's window, or starting ChairPlay minimized, takes it to ChairPlay's icon there, off the taskbar, with the AltScreen and the controls. A click on the icon shows them or hides them again.

### Changed

- The controls window has no taskbar button of its own: it belongs to CarPlay's window, stays above it, and hides while it is minimized.
- Without WebView2, the car button on CarPlay's home screen no longer minimizes ChairPlay's window.

[Release notes](docs/RELEASE-NOTES-1.1.4.md) · [Changes since v1.1.3](https://github.com/NumberOneBot/ChairPlay/compare/v1.1.3...v1.1.4)

## 1.1.3 - 2026-11-25

### Added

- Another app on this PC can work CarPlay through the telemetry file: the knob, select, back, home, media, calls, Siri, the AltScreen map's zoom, and ChairPlay's volume. Nothing needs to be bound in ChairPlay, and no global shortcut is needed while that app has the keyboard. See [Integrations](docs/INTEGRATIONS.md).
- Another app that says it is paused pauses the iPhone's music as a car switched off does, and plays it again as the app goes on.
- Another app can set CarPlay's display for the car it shows, its picture's size and physical width, the driver side, and the dock, through the telemetry file: ChairPlay reconnects to take it, and keeps it until it restarts, its own display settings unchanged. It can also set CarPlay's light or dark theme, which changes at once, without a reconnect, and touch CarPlay's picture as a click in the window does.
- The shared picture's status file says whether the app's car display shows CarPlay or the car's own screen, as a car decides it: the armchair (or Back on CarPlay's home screen) goes to the car's own screen, Siri and calls show CarPlay while they last, and the app's own CarPlay button goes back to CarPlay.
- The shared picture's status file is there whenever ChairPlay runs, with picture sharing off too, and gives ChairPlay's version and the port of its local API, so a launcher can tell that ChairPlay runs and work it.
- ChairPlay can start minimized: its window follows **Run: Minimized** in a shortcut, `start /min`, or an app that starts it minimized.

### Changed

- **Drive from other apps** on the Experiments page is now **Receive from other apps**, and it works without GPS spoofing. A telemetry record moves the GPS car only with its new position flag (bit 8) set.
- With **GPS method > CarPlay**, each update gives the iPhone the car's position, course, speed, and wheel speed of one moment, all at one rate, 4 times a second. Before, the wheel speed went in batches sampled on a timer of its own. The rate is saved as `gps.carplay.rate` (was `gps.rate`), beside `gps.usb.rate`.
- Internationalization begins, for versions on other systems such as Linux: the settings page takes its texts that name Windows, the controls only some systems have, and its buttons to the system's settings by the system ChairPlay runs on. Nothing changes on Windows.

[Release notes](docs/RELEASE-NOTES-1.1.3.md) · [Changes since v1.1.2](https://github.com/NumberOneBot/ChairPlay/compare/v1.1.2...v1.1.3)

## 1.1.2 - 2026-11-24

### Added

- With USB GPS ready, the GPS page says that the iPhone takes its time zone from its location, so its clock changes as the car crosses time zones, and that turning off the automatic time zone on the iPhone keeps it.

### Changed

- The installer is 72 MB instead of 93 MB, and the portable zip 87 MB instead of 104 MB: they leave out the FFmpeg libraries and the BouncyCastle classes ChairPlay never loads. ChairPlay also no longer unpacks 50 MB of FFmpeg libraries into the `.javacpp` folder of the user's profile at its first start: it loads them from its own folder. The `ffmpeg-*` and `javacpp-*` folders that earlier versions left in `%USERPROFILE%\.javacpp\cache` can be deleted.

### Fixed

- **Forget** on the Connection page left the CarPlay session running, music and all, and the iPhone's pairing in force until ChairPlay restarted. It now ends the session and drops the pairing at once.
- Updating or uninstalling ChairPlay while it ran from the Start menu stopped with a "GetMessage() failed" message, and Setup could not replace ChairPlay.exe until it was closed. Setup now closes only ChairPlay itself, and its launcher ends with it.
- After **Forget**, Get started counted the iPhone as paired as long as Windows still listed it in its Bluetooth devices, though that pairing no longer works once the iPhone forgets the car, and ChairPlay kept calling the iPhone in vain. **Pair the iPhone** now stays open and says to remove the iPhone in Windows' Bluetooth settings, with **Open Bluetooth settings**, and to forget the car on the iPhone.

[Release notes](docs/RELEASE-NOTES-1.1.2.md) · [Changes since v1.1.1](https://github.com/NumberOneBot/ChairPlay/compare/v1.1.1...v1.1.2)

## 1.1.1 - 2026-11-23

### Changed

- The USB GPS helper takes 52 MB in 175 files instead of 98 MB in about 6,400: it leaves out the packages it never runs.

### Fixed

- With USB GPS running, a new CarPlay connection (**Reconnect**, a changed setting that reconnects, or a lost connection) kept calling the iPhone over Bluetooth and never connected: the iPhone refuses the call while a USB GPS session is open. ChairPlay now closes the USB GPS session before it calls the iPhone and resumes it once the iPhone answers; the car stands meanwhile.
- With USB GPS on and Apple's USB service not running (Apple Devices not opened since Windows started), **Settings > GPS** asked for a USB cable even when the iPhone was connected. It now says to open Apple Devices and connect the iPhone, with **Open Apple Devices**, and the switch waits until the service answers. USB GPS then resumes by itself.

[Release notes](docs/RELEASE-NOTES-1.1.1.md) · [Changes since v1.1.0](https://github.com/NumberOneBot/ChairPlay/compare/v1.1.0...v1.1.1)

## 1.1.0 - 2026-11-22

### Added

- **USB GPS** (**Settings > GPS > GPS method > USB**) sets the iPhone's location over a USB cable while CarPlay stays on Wi-Fi, with no 80 km limit around the iPhone's real place. It needs iOS 17.4 or later. A method chosen while CarPlay is connected applies at the next connection.
- **USB setup** gets an iPhone ready for USB GPS once, step by step, checking each step itself and going on when it is done:
  1. **Connect iPhone** asks for a data-capable USB cable and an unlocked iPhone. It checks for Apple's USB drivers: without them it opens **Apple Devices** in the Microsoft Store (iTunes works too); with Apple Devices installed but not running, it opens it.
  2. **Trust this computer** waits for **Trust** and the passcode on the iPhone.
  3. **Turn on Developer Mode**: on recent iOS versions **Show Developer Mode** makes it appear in **Settings > Privacy & Security** on the iPhone. The iPhone then restarts, and after it **Turn On** confirms it.
  4. **Install developer tools** downloads the developer disk image for the iPhone's iOS version from the public DeveloperDiskImage repository on GitHub, keeps it in the app folder's `cache\developer-tools`, and mounts it on the iPhone. A package already downloaded is reused.
  5. **Finish setup** starts USB GPS, or just ends the setup while the simulation is off.

  ChairPlay talks to the iPhone through Apple Mobile Device Service, which Apple Devices or iTunes installs, and a helper in the app's `helper` folder. Nothing else is installed on the PC.
- **City presets** put the USB GPS car on a busy road in one of ten cities.
- **Track playback** (**Settings > GPS**, with USB GPS) opens a GPX or VBO recording and plays it as the GPS car: Play, Pause, Stop, seeking back and forward by 10 s and 1 min, a speed from ×0.25 to ×10, and the recording's time and distance. While it plays, the arrow keys and the gamepad don't move the car, and with **Drive mode** on the gauges show the recording's speed, its revs and gear when it has them, and its throttle and brake, as recorded or worked out from the speed. At the end the car stays at the recording's last point.
- The `tracks` folder next to ChairPlay.exe holds two sample recordings, George Russell's pole lap of the 2024 Las Vegas GP from his pit box (VBO) and a lap of the Nordschleife (GPX), and **Open…** starts there until a file is opened from another folder.
- A GPX recording with ChairPlay's telemetry extension sets the gauges' scales: its red line and top speed, or a scale wide enough for its highest speed and revs. They stay after the recording ends, until the keys, the gamepad, or a game drive the car.
- **Settings > Application > Theme** gives the settings a light theme, White, or a dark one: Slate, the new default, Black, as before, Graphite, Teal, or Dracula. `ui.tint.controls=true` in settings.properties gives it to the controls window too.
- The mouse's back button goes back in the CarPlay and AltScreen windows.
- The keyboard's media keys, Previous track, Play/Pause, and Next track, control the iPhone's music while a ChairPlay window has the focus, whatever the key bindings say. Other players don't get them meanwhile; the volume keys stay with Windows.
- **About > Version** offers a newer release that the update check found, with **Download**, until that version is installed. The update dialog's **Open** goes to the latest release's page.
- A card on top of the settings asks for a coffee once CarPlay has run for two hours. **Buy me a coffee** or **I already did** ends it; **Later** asks again in three days.
- The first start after an update to a new minor or major version shows a Windows notification with the release's main change, or the coffee ask, and **What's new**.

### Changed

- **Application** takes the place of **Experiments** and holds the app's own settings: both windows' **Always on top** and **Bring to front on a call**, **Theme**, the settings browser, logs, integrations, and the HUD demo.
- A new install asks the iPhone for H.264 video. **Settings > CarPlay > Video codec** can still offer H.265, and settings from an earlier version keep their codec.
- Global shortcuts leave Enter and Escape to the app that has the focus.
- The GPS page no longer has the **Updates** row or the speed and heading switches. CarPlay GPS sends the position 4 times a second with the speed and heading, and USB GPS 10 times a second. `gps.rate` and `gps.usb.rate` take any number from 1 to 20 as a hand edit, and `gps.wheel.speed` and `gps.heading.send` stay in settings.properties.
- Every gauge style shows the heading arrow, whatever the wheel shows.
- **Settings > CarPlay** and **AltScreen** stay open while the iPhone connects. A change the connection has already read is marked to apply at the next one.
- **Settings > Connection** says at once when the iPhone has answered over Bluetooth and is joining the Wi-Fi, not only after the attempt fails. The error that follows also names CarPlay turned off for this PC on the iPhone.
- Apple Spatial Audio plays in 5.1 on 7.1 speaker setups instead of stereo.
- The settings window has a new look. The toolbar is translucent and the page scrolls under it, the list of pages floats beside the page, and a page shorter than the window sits in its middle. In a wide window the page keeps to 760 px.

### Fixed

- In full screen, choosing ChairPlay on CarPlay's home screen made the screen blink and left CarPlay showing. The window now leaves full screen and shows the settings; **F** takes it back to full screen.

[Release notes](docs/RELEASE-NOTES-1.1.0.md) · [Changes since v1.0.11](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.11...v1.1.0)

## 1.0.11 - 2026-11-10

### Added

- **Settings > GPS > Gauge style** chooses the GPS car's dials: German, as before, Italian, or British ([compare them](docs/images/gauge-styles.png)).
- **Experiments > HUD demo > Gauges** runs the gauges up and down on the AltScreen in the style set, without an iPhone or the GPS.
- An app driving the GPS car can send the throttle, the brake, the steering wheel's angle, and the car's top speed. The gauges show the pedals and the wheel, and the speedometer's scale runs to the top speed. See [Integrations](docs/INTEGRATIONS.md).

### Changed

- An app's red line and top speed stay on the gauges after it stops sending, until the gamepad or keys drive the GPS car again.
- The GPS car parks and stops its engine after standing 5 seconds instead of 10.
- Setup and the uninstaller close a running ChairPlay themselves and end its CarPlay session as closing the window does.

### Removed

- **Send satellites in view**, with its almanac download and cache. The iPhone showed no difference with it.

[Release notes](docs/RELEASE-NOTES-1.0.11.md) · [Changes since v1.0.10](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.10...v1.0.11)

## 1.0.10 - 2026-11-09

A maintenance release: little changes on the outside, much on the inside. The code that calls Windows is now kept apart from the rest of ChairPlay, which makes the next large features and releases simpler to build.

### Changed

- Switching from CarPlay to the settings no longer flickers, and the settings show sooner.
- ChairPlay does less work in the background. It reads the PC's network addresses and sound devices once as it starts, and the logs and screenshots folder sizes as **Experiments** opens. It no longer looks for a game's telemetry on every frame.

### Fixed

- A saved change that applies at the next connection was marked only next to its field. The toolbar now shows it too.
- A change's mark stayed after its value was set back.

[Release notes](docs/RELEASE-NOTES-1.0.10.md) · [Changes since v1.0.9](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.9...v1.0.10)

## 1.0.9 - 2026-11-09

### Added

- The settings open in any browser on this PC at http://localhost:7529 (7529 spells PLAY on a phone keypad), alongside ChairPlay's window. **Settings > Connection > Settings browser** changes the port, opens the browser, and with **Allow access from the local network** opens the settings to a phone or another PC at the addresses it lists.
- **Experiments > Integrations**, for other apps on this PC: **CarPlay picture** publishes the CarPlay screen as a shared texture another app can show, and **GPS car** lets another app drive the GPS car with its position, heading, and speed, its rpm, gear, and red line shown on the gauges. The interface is described in [Integrations](docs/INTEGRATIONS.md).
- When the iPhone stops answering, both windows' titles say **iPhone not responding** after 5 seconds, until it answers again or ChairPlay reconnects. The picture used to stand still with no sign, while buffered music played on.
- **Settings > Audio** shows **Spatial** in the Buffer row while music plays as spatial audio.

### Changed

- The connection, the screens, the controls, and the iPhone's data are restructured into shared parts, ahead of support for Android Auto phones in a later version.

### Fixed

- No sound in Buffered mode from apps that send no audio cookie at all, such as YouTube on recent iOS.
- Music that was playing as ChairPlay connected stayed silent until stop and play.
- After a reconnect, music sometimes stayed silent until stop and play.

[Release notes](docs/RELEASE-NOTES-1.0.9.md) · [Changes since v1.0.8](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.8...v1.0.9)

## 1.0.8 - 2026-11-06

### Added

- An incoming call flashes the CarPlay window's taskbar button while it rings. Turn on **CarPlay > Window > Bring to front on a call** to also show the window and bring it to the front.

### Changed

- The GPS car's speed is limited only by the end of the speedometer, 300 km/h or 180 mph, with a seventh gear. It used to stop near 268 km/h.
- Only one copy of ChairPlay runs at a time. A second copy started from another folder, installed or portable, says so and closes.

### Fixed

- When Windows hides the PC's Wi-Fi network from desktop apps (location off, on Windows 11 24H2 and later), ChairPlay said to connect a network cable. It now says to turn on location for desktop apps and opens the location settings.

[Release notes](docs/RELEASE-NOTES-1.0.8.md) · [Changes since v1.0.7](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.7...v1.0.8)

## 1.0.7 - 2026-11-06

### Fixed

- GPS simulation turned on with no coordinates started at 0, 0 and sent the iPhone no position. It now starts where Windows locates the PC, and saves that place as the start. Coordinates already set are kept.

[Release notes](docs/RELEASE-NOTES-1.0.7.md) · [Changes since v1.0.6](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.6...v1.0.7)

## 1.0.6 - 2026-11-05

### Added

- A portable build, ChairPlay-1.0.6-portable.zip: unpack it to any folder you can write to and run ChairPlay.exe. Its data stays in that folder.
- Update checks. At startup ChairPlay looks for a newer release and offers to open the Releases page. Turn it off, or check at any time, in About.
- The Wi-Fi step of Get started can be reopened after it's done, from the pencil next to the network name, to correct the network or password.
- A hint next to the Wi-Fi fields in Get started and Settings > Connection: use an existing network that both the PC and the iPhone can reach.
- Settings > Audio shows which device Windows default currently plays on and records from.

### Changed

- The iPhone keeps its own on-screen keyboard while CarPlay is connected. Typing in CarPlay from the PC keyboard works as before.
- ChairPlay no longer runs PowerShell. It reads the firewall, network adapters and location through Windows directly, and adds the firewall rule with one administrator prompt.
- The window opens sooner: the firewall is read after it opens, and spatial audio is checked at the connection.
- The firewall check counts ChairPlay's rule only for this copy of the app. Adding the rule also removes ChairPlay's rules left for a copy that was moved or removed.
- The WebView2 cache is kept in the app folder with the other data. The installer removes the old one.

### Fixed

- A black screen after reconnecting at 1920×1080, while touches still reached the iPhone.
- No sound in Buffered mode from YouTube and some other apps, with YouTube's video holding still on the iPhone.
- Replacing a shown Wi-Fi password: the field showed the old one again.
- Letters typed as symbols (÷, ©, ≠) after switching the Windows keyboard layout with Alt+Shift.
- ChairPlay could refuse to start over an unplugged audio device saved in the settings, which now gives way to the Windows default, or a damaged pairing file, now set aside. A settings file it can't read is now named in the error.

[Release notes](docs/RELEASE-NOTES-1.0.6.md) · [Changes since v1.0.5](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.5...v1.0.6)

## 1.0.5 - 2026-11-03

### Added

- Buffered music playback for supported iPhone apps, now selected by default, with stream state and buffered audio shown in seconds and KB. A saved Standard preference is preserved.
- Apple Spatial Audio through APAC 5.1 in Buffered mode, with its decoder included. Output automatically follows the Windows device's 5.1 or stereo configuration, and the buffer status shows 5.1 output or stereo downmix. If the decoder is unavailable, ChairPlay offers Buffered AAC only.
- Optional global keyboard shortcuts on Windows, using the existing bindings while another app has focus, including full screen. The focused app still receives the keys.
- Independent, saved Always on top switches for CarPlay and AltScreen, applied immediately from each screen's Window section.

### Fixed

- Held keyboard controls could remain pressed when a ChairPlay page lost focus or a modifier key was released before the main key.
- Inconsistent Appearance section headings on the CarPlay and AltScreen settings pages.
- Missing LIVI attribution and credit for LuKa's APAC work in the app and README.

[Release notes](docs/RELEASE-NOTES-1.0.5.md) · [Changes since v1.0.4](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.4...v1.0.5)

## 1.0.4 - 2026-11-01

### Added

- H.265 (HEVC) video for CarPlay and AltScreen. Both H.264 and H.265 are offered by default, and the iPhone chooses the stream format. H.264-only mode is available in Settings > CarPlay.
- Hardware video decoding for both screens, enabled by default, with automatic software fallback. Software decoding can also be selected in Settings > CarPlay.
- The active video codec in each window title, after the resolution.

[Release notes](docs/RELEASE-NOTES-1.0.4.md)

## 1.0.3 - 2026-11-01

### Added

- Ethernet connection. A single adapter is selected automatically; multiple adapters can be selected in Get started and Settings > Connection.
- Brief volume and mute feedback in the Controls window title, or the main window title when Controls is hidden.

### Changed

- Update the CarPlay core to DiPlay 0.2.22: bound network control input and binary plist decoding, and restrict secondary connections and timing replies to the connected iPhone.
- Avoid building protocol trace dumps when trace logging is disabled.
- Use smaller PCM microphone packets when needed to fit the network MTU.

[Release notes](docs/RELEASE-NOTES-1.0.3.md) · [Changes since v1.0.2](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.2...v1.0.3)

## 1.0.2 - 2026-10-27

### Added

- MFi files bundled with the installer; no manual certificate setup.
- **F** toggles full screen for CarPlay or AltScreen and restores the previous window state. Shortcut configurable.
- Basic keyboard text input in CarPlay, enabled by default; uses the iPhone's layout, with limited editing support.
- CarPlay presets: **1080×1080**, **2560×1080** (2.5K Wide), and **2560×1440** (2.5K).
- **GPS → Speed units** switches the speedometer and speed readings between **km/h** and **mph**, up to 180 mph.
- Compass arrow in the tachometer when the wheel follows steering input.

### Changed

- Wheel follows steering input by default; saved modes are preserved.
- CarPlay streams wider than 1280 pixels can shrink to **1280 screen pixels wide**, regardless of Windows scaling.

[Release notes](docs/RELEASE-NOTES-1.0.2.md) · [Changes since v1.0.1](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.1...main)

## 1.0.1 - 2026-10-27

### Added

- Experimental **Send satellites in view** predicts GPS satellites from the virtual car's position and time.
- Background almanac refresh and offline cache; unavailable data does not interrupt position or speed updates.

### Changed

- Get started skips the MFi step when both files are present and restores it if either disappears.
- Longer sixth gear: about 268 km/h with the default car, a 280 km/h limiter, and a speedometer up to 300 km/h.

### Notes

- Satellite reports are off by default; reconnect after enabling. Signal levels are simulated; no proven range increase.

[Release notes](docs/RELEASE-NOTES-1.0.1.md) · [Changes since v1.0.0](https://github.com/NumberOneBot/ChairPlay/compare/v1.0.0...main)

## 1.0.0 — 2026-10-26

First public release:

- Wireless Apple CarPlay on Windows 10 and 11, with mouse and keyboard controls.
- Music, calls, and Siri through selectable PC audio devices.
- Get started checks for MFi files, firewall access, Bluetooth pairing, and Wi-Fi configuration.
- Experimental AltScreen with a map, turn card, and HUD with animated 3D maneuvers.
- Experimental GPS spoofing with a virtual car controlled by keyboard or gamepad.
- Per-user Windows installer that preserves settings, pairing, and MFi files on update.

[Published release](https://github.com/NumberOneBot/ChairPlay/releases/tag/v1.0.0)
