# ChairPlay 1.2.3

This update shows the playing track in Windows' media panel and the iPhone's battery in the CarPlay window's title, adds the iPhone's messages as Windows notifications, and makes Fluent the default look.

## What's changed

- **iPhone messages.** New SMS and iMessage messages show as Windows notifications while the iPhone is connected over Bluetooth, with CarPlay running or not. Allow them once on the iPhone, in **Settings › Bluetooth**, the info button next to this PC; if the switch isn't there, turn the iPhone's Bluetooth off and on while ChairPlay runs. Messages that arrive while ChairPlay is closed aren't shown later. **Show iPhone notifications** on the Application page turns them off, and **Flash taskbar › On a notification** makes them flash the CarPlay window's taskbar button for a few seconds. Other apps' notifications show the same way where the iPhone has a Bluetooth LE connection to the PC.
- **Bring to front on a notification** follows the iPhone's messages and notifications instead of the notification's sound, and no longer reacts to Siri. It sits with the call's switch in **Calls and notifications** on the Application page. Notifications, their taskbar flash, and Bring to front are still in progress, and later releases will change them further.
- **Windows' media panel.** The playing track, its artist, album, and cover show over the volume flyout, in quick settings, and on the lock screen while CarPlay plays. Its previous, play/pause, and next buttons control CarPlay.
- **Battery in the title.** **Show iPhone battery in the title** on the Application page puts the iPhone's charge in the CarPlay window's title while CarPlay runs, with a bolt on the charger.
- **Fluent is the default look**, with the System theme, which follows Windows' light or dark mode. A look chosen before stays.
- **Forget** on the Connection page also removes the iPhone's pairing in Windows. To pair again, forget this PC on the iPhone too, in **Settings › Bluetooth** and in **Settings › General › CarPlay**.
- **Another app's car display.** While another app gives the car's display, the CarPlay page shows its size, with its own display fields held and a notice at its top until the app stops giving it. The app can also ask for rounded corners, which apply over **Corners**. The app's driver side and dock apply only while **Dock** is Auto, and its theme only while **Theme** on the CarPlay page is System. While CarPlay connects again, the picture shared with the app shows ChairPlay's icon and Connecting on black, for up to 30 s. The app can also bring ChairPlay's main window to the front, from the taskbar or the system tray too. See [Integrations](INTEGRATIONS.md).
- **Faster exit.** ChairPlay closes in about a second instead of some 8, so a restart or an update waits less.
- **Fixes.** After Windows woke from sleep, the CarPlay window could draw in wrong colors until ChairPlay restarted. Minimizing or restoring a ChairPlay window no longer tears its title bar from the page under it. Gamepad and wheel inputs no longer act on CarPlay while another app is in front after ChairPlay started behind it, unless **Global controllers** is on.

## Install or update

Download **ChairPlay-1.2.3-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.3-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.3/CHANGELOG.md) · [Changes since v1.2.2](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.2...v1.2.3)
