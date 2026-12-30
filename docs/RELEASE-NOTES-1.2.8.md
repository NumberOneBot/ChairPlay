# ChairPlay 1.2.8

This update fixes ChairPlay not opening after its window was closed maximized.

## What's changed

- **ChairPlay opens after its window was closed maximized.** Before, it started with its window hidden, and one more start said that ChairPlay is already running. The window now opens maximized, as you left it ([#23](https://github.com/NumberOneBot/ChairPlay/issues/23)).
- **Errors end ChairPlay with a message.** When an error closes ChairPlay's windows, a message now gives the reason and the log's name, and ChairPlay ends. Before, it kept running with no window, and the next start said that ChairPlay is already running.
- **A wrong value in `settings.properties` no longer closes ChairPlay.** This happened when another app changed its screen while the file, edited by hand, had a value ChairPlay cannot use. The last screen now stays, and the log says which value is wrong.
- **The CarPlay window keeps the picture's shape with another app's screen.** When that screen's pixels are not square, the window stretched or squeezed the picture. It now shows it as that screen does.
- **The log shows how ChairPlay closes.** At its default level, the log now has each step of closing, and a start that ends because ChairPlay is already running. Attach it to an issue if ChairPlay does not close or start.

## Install or update

Download **ChairPlay-1.2.8-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.8-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.8/CHANGELOG.md) · [Changes since v1.2.7](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.7...v1.2.8)
