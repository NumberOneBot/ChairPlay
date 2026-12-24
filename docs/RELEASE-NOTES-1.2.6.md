# ChairPlay 1.2.6

This update adds Loudness for quiet music and volume that rises with the car's speed, lets another app give its screen's safe area, fixes connecting with a safe area set, and starts USB GPS again after its session is lost.

## What's changed

- **Safe area from another app.** Another app can give its screen's safe area, and whether CarPlay draws its wallpaper or black outside it. The CarPlay page shows both while that app controls them.
- **Layouts switch without a reconnect.** When an app has several layouts of one size with their own safe areas and docks, CarPlay moves between them at once.
- **Loudness.** Turn on **Loudness** on the Audio page, and quiet music keeps its bass and treble, which the ear loses first at low volume. The boost starts below 80% of ChairPlay's volume and grows as you turn it down, up to 12 dB at 5%. Choose **Bass + treble** or **Bass**. Calls, Siri, and navigation prompts stay as they are. Loudness follows ChairPlay's volume, not Windows' volume.
- **Volume with speed (GALA).** While another app sends its car's speed, CarPlay can play louder the faster the car goes: music, prompts, calls, and Siri alike. `audio.speed.volume` in the settings file sets it from 0 (off, the default) to 7, each level 2 dB more at 180 km/h. The volume rises and falls smoothly and never passes 100%, so at full volume there is nothing to add.
- **Binaural 3D is off by default.** To hear the music from the car's door speakers in headphones, turn it on with `audio.head=true` in the settings file, or in the app that sends the player's head.
- **CarPlay window of any shape.** Turn off **Keep the picture's shape** on the Application page, and each side of the CarPlay window resizes on its own, with black around the picture.
- **Close to the system tray.** Turn on **Close to the system tray** on the Application page, under **Minimize to the system tray**, and the CarPlay window's close button takes all windows to the system tray while CarPlay keeps running. **Exit** in the icon's menu closes ChairPlay.
- **Connecting with a safe area.** With a safe area set and **Corners** on **Square**, the iPhone connects again instead of ending every connection at once. CarPlay keeps its rounded corners while a safe area is set.
- **Very wide AltScreen.** On an AltScreen more than about 3.3 times as wide as high, such as 1920 × 480, the virtual car's gauges show, and small gauges no longer leave the controls window gray with "The app is not answering".
- **Upright screens.** On another app's upright screen, the volume and brightness bars and the splash are sized by its width and no longer take most of it.
- **Values of settings that are off.** A choice that is off shows its value, dimmed, so the CarPlay page says what another app set.
- **USB GPS starts again.** When the USB GPS session is lost while the iPhone stays plugged in, ChairPlay starts it again, so the iPhone's own apps, such as Compass, keep getting the car's place without unplugging the cable.
- **ChairPlay started twice.** Starting ChairPlay a second time while it runs no longer makes the first one close with an error, and no longer takes the picture away from another app that shows it. The second one says that ChairPlay is already running, and closes.
- **Shared picture's right edge.** The picture shared with another app no longer shows a light line along its right edge when its width isn't a multiple of 8 px.

## Install or update

Download **ChairPlay-1.2.6-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.6-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.6/CHANGELOG.md) · [Changes since v1.2.5](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.5...v1.2.6)
