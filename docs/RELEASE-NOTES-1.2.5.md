# ChairPlay 1.2.5

This update adds a car's NAV, MEDIA, and PHONE keys, keeps another app's input profile from working CarPlay while CarPlay isn't on the car's screen, and gives the car button an icon that suits CarPlay's dark theme.

## What's changed

- **Maps, Media, and Phone keys.** A new first row in the controls window opens CarPlay's navigation app, Now Playing, and the Phone app, as a car's NAV, MEDIA, and PHONE keys do. They can be bound to keys, a gamepad, or a wheel on the Input page.
- **New default keys.** Drive mode is on F5 by default, and F2 shows or hides the controls window. Bindings of your own stay as they are.
- **Siri key lights while Siri listens.** The Siri key in the controls window lights blue while Siri listens.
- **Another app's profile follows the car's screen.** While another app holds an input profile, all its bindings work while CarPlay shows on the car's screen, during a call or Siri too. While the car's own screen shows, only **Car screen** and **Siri** act, and none while the car is switched off or the app's window is not in front. While the keys are limited, a lock shows after the profile's name on the Input page and in the window's title. **Limit another app's profile** on the Input page, on by default, turns this off.
- **Car button for both themes.** The car button's icon on the CarPlay home screen is now a light armchair on dark, which reads in CarPlay's light and dark themes alike. Each update puts it over `carplay-icon.png`, so an image of your own needs another name, set in `car.icon`.
- **Windows minimize on their own.** With **Minimize to the system tray** on, each window goes to the tray alone as it is minimized: minimizing CarPlay's window no longer takes the AltScreen and the controls there with it.
- **Screens with non-square pixels.** Another app can send its screen's height in millimetres, and CarPlay is drawn for a screen whose pixels aren't square, with the volume and brightness bars and the splash in the same shape.
- **No clicks in the music.** Turning the app's volume, play, pause, a seek, and a new track no longer click.
- **Music stays paused in menus.** A track or station chosen just before another app pauses no longer starts playing in its menu.
- **The car's own screen stays through a reconnect.** While another app's car display shows the car's own screen, a reconnect no longer brings CarPlay back onto it.
- **Another app's tray icon.** Through the local API, another app can keep ChairPlay's windows in its own system tray icon, and ChairPlay then shows no icon of its own.
- **Map arrow with USB GPS.** With USB GPS, the map's arrow in CarPlay turns with the car's course instead of the iPhone's compass.
- **Update counts.** The first time ChairPlay shows a new version, it tells chairplay.app its own version and the new one, and the update's download links count the click there. No IP address or cookie is kept.
- **Fixes.** With Binaural 3D on, music no longer skips as a track starts, after a pause, or after a seek. The Controls and AltScreen keys bring back a minimized window at the first press. Changing profiles on the Input page no longer drops another app's profile while its cursor is on. A release's log says more about Windows and each session.

## Install or update

Download **ChairPlay-1.2.5-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.5-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.5/CHANGELOG.md) · [Changes since v1.2.4](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.4...v1.2.5)
