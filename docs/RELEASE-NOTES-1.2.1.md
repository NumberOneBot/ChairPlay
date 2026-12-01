# ChairPlay 1.2.1

This update tells you on the desktop when a call comes in, when the iPhone speaks, and when it sounds a notification: calls go to Windows' notifications, the CarPlay window's taskbar button flashes, and with a switch on, the window comes to the front.

## What's changed

- **Calls in Windows' notifications.** Each incoming call leaves one notification in Windows' notification center, with the caller's name and number: incoming, then answered, missed, or declined. It pops up on screen, with **Answer** and **Decline**, only while the CarPlay window isn't in front and **Bring to front on a call** is off; otherwise CarPlay shows the call already.

- **Voice prompts.** While the iPhone ducks the music to speak, for a navigation prompt or Siri, the CarPlay window's taskbar button flashes. Turn on **Bring to front on a voice prompt** in the Windows group of the Application page to bring the window to the front as well.
- **Notifications (experimental).** A notification's sound on the iPhone flashes the taskbar button while it plays, and **Bring to front on a notification** brings the window to the front. ChairPlay tells a notification by its sound alone, so CarPlay must sound it: in CarPlay, open Settings > Announce Messages, turn on Announce Messages, and select Turn on Announcements.

## Install or update

Download **ChairPlay-1.2.1-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.1-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.1/CHANGELOG.md) · [Changes since v1.2.0](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.0...v1.2.1)
