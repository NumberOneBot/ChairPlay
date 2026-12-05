# ChairPlay 1.2.2

This update adds a volume for the iPhone's short sounds, lets another app fill the gauges without a position, lights the controls window's buttons while their inputs are held, and makes the CarPlay window follow a light settings theme.

## What's changed

- **Prompts and alerts volume.** A slider on the Audio page sets how loud notification sounds, navigation prompts, and screen taps play, in percent of the app's volume. The iPhone sends all three on one stream, so the slider sets them together.
- **Gauges without a position.** Another app can fill the gauges with speed, rpm, gear, and pedals through the telemetry file without giving a position (bit 14). The GPS car stays where it is, and the gauges show with the GPS on or off. See [Integrations](INTEGRATIONS.md).
- **Held inputs in the controls window.** The controls window lights a button while its key, gamepad button, or wheel button is held, so you can see what each input does.
- **Light window with a light theme.** The CarPlay window stayed black under a light theme: its title bar and its ground until the settings drew. While the settings show, both now take the page's light color with Classic's White, Fluent's Light, and Fluent's System while Windows is light; over CarPlay the title bar stays black. The screen shown while ChairPlay connects on its own follows the theme too.

## Install or update

Download **ChairPlay-1.2.2-setup.exe** from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. Installation does not require administrator rights. Updates preserve settings, iPhone pairing, and MFi files. For the portable build, download **ChairPlay-1.2.2-portable.zip**: close ChairPlay, delete the **app**, **runtime**, and **helper** folders, and unpack the new zip over the old one.

For problems, use **About > Report a problem** to include the app version in a new issue.

[Full changelog](https://github.com/NumberOneBot/ChairPlay/blob/v1.2.2/CHANGELOG.md) · [Changes since v1.2.1](https://github.com/NumberOneBot/ChairPlay/compare/v1.2.1...v1.2.2)
