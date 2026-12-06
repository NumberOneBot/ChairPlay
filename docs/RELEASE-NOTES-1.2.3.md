# ChairPlay 1.2.3

This update brings the iPhone's notifications to Windows over Bluetooth, shows the playing track in Windows' media panel and the iPhone's battery in the CarPlay window's title, pairs the iPhone from ChairPlay itself, and makes Fluent the default look.

## Pair your iPhone again

If your iPhone was paired with an earlier version, pair it again once to get its notifications. Windows Settings pairs it over classic Bluetooth only, and the notifications need a Bluetooth LE pairing. On the **Connection** page, select **Pair again**. On the iPhone, open **Settings › Bluetooth**, tap the info button next to this PC, tap **Forget This Device**, keep that screen open, and select **Pair** in ChairPlay. CarPlay works as before until then.

## What's changed

- **iPhone notifications.** The iPhone's notifications show as Windows notifications, over Bluetooth, with CarPlay connected or not. One delivered quietly on the iPhone goes to the notification center without popping up; the others pop up. **Show iPhone notifications** on the Application page turns them off, and **Flash taskbar button** makes the ones that pop up flash the CarPlay window's taskbar button for a few seconds.
- **Pairing in Get started.** ChairPlay pairs the iPhone itself: open Settings › Bluetooth on the iPhone, select **Pair**, and confirm on the iPhone. The PC now needs Bluetooth 4.0 or later with Bluetooth LE.
- **Bring to front on a notification** follows the iPhone's notifications instead of the notification's sound, and no longer reacts to Siri. It now sits with the call's switch in **Calls and notifications** on the Application page.
- **Windows' media panel.** The playing track, its artist, album, and cover show over the volume flyout, in quick settings, and on the lock screen while CarPlay plays. Its previous, play/pause, and next buttons control CarPlay.
- **Battery in the title.** **Show iPhone battery in the title** on the Application page puts the iPhone's charge in the CarPlay window's title while CarPlay runs, with a bolt on the charger.
- **Fluent is the default look**, with the System theme, which follows Windows' light or dark mode. A look chosen before stays.

## Install or update

Download **ChairPlay-1.2.3-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.3-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.3/CHANGELOG.md) · [Changes since v1.2.2](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.2...v1.2.3)
