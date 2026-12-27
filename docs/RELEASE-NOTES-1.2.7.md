# ChairPlay 1.2.7

This update keeps the CarPlay and AltScreen windows in full screen from start to start and through a reconnect, and makes Loudness's treble a little milder.

## What's changed

- **Full screen is remembered.** A CarPlay or AltScreen window that is in full screen when you close ChairPlay opens in full screen the next time.
- **Full screen stays on.** The CarPlay window no longer leaves full screen when the iPhone disconnects or when you open the settings: the connection status, the settings, and CarPlay all show in full screen. Press **F** to leave it, over the settings too.
- **Swipes work in more apps.** ChairPlay now tells CarPlay that its screen is a touchscreen, so dragging the mouse swipes in apps that ignored it before, such as Waze. CarPlay also shows scroll buttons in its lists. To hide them, choose **None** in **Touchscreen** on the CarPlay page: some apps then ignore swipes.
- **Signal in the title.** Turn on **Show iPhone signal in the title** on the Application page to see your iPhone's cellular signal in the CarPlay window's title, after its battery.
- **Num Lock turns the number pad's shortcuts off.** With Num Lock off, its digits and decimal point no longer work CarPlay while another app is in front: that app gets them as arrows, Home, or Insert.
- **Milder treble in Loudness.** **Loudness** on the Audio page boosts the treble of quiet music by up to 10 dB, not 12. The bass keeps its 12 dB.
- **Speakers' places in Binaural 3D.** The app that sends where your head is now also says where the car's speakers are. Until that app is updated, Binaural 3D has no effect with it.

## Install or update

Download **ChairPlay-1.2.7-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.7-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.7/CHANGELOG.md) · [Changes since v1.2.6](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.6...v1.2.7)
