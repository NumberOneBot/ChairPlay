<p align="center">
  <img src="packaging/icon/chairplay-1024.png" alt="ChairPlay app icon" width="128" height="128">
</p>

<h1 align="center">ChairPlay</h1>

<p align="center"><strong>Wireless CarPlay on your Windows PC</strong></p>

<p align="center"><strong><a href="https://chairplay.app/">chairplay.app</a></strong></p>

<p align="center">
  <a href="https://github.com/NumberOneBot/ChairPlay/releases/latest"><img src="https://img.shields.io/github/v/release/NumberOneBot/ChairPlay?style=flat&amp;label=Latest%20release" alt="Latest release"></a>
  <a href="https://github.com/NumberOneBot/ChairPlay/releases"><img src="https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fraw.githubusercontent.com%2FNumberOneBot%2FChairPlay%2Frelease-download-stats%2Frelease-downloads.json&amp;query=%24.display&amp;style=flat&amp;label=Downloads&amp;color=brightgreen" alt="Total downloads"></a>
  <a href="https://github.com/NumberOneBot/ChairPlay/graphs/commit-activity"><img src="https://img.shields.io/github/commit-activity/m/NumberOneBot/ChairPlay?style=flat&amp;color=blue" alt="Monthly commit activity"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat" alt="License: GPL-3.0"></a>
  <a href="https://www.buymeacoffee.com/alexstrelets"><img src="https://img.shields.io/badge/Support-%E2%9D%A4-ea4aaa?style=flat" alt="Support ❤"></a>
</p>

<p align="center">
  <a href="https://github.com/NumberOneBot/ChairPlay/releases/latest"><img src="https://img.shields.io/badge/Download-0078D4?style=for-the-badge" alt="Download"></a>
</p>

Listen to music, use navigation, take calls and talk to Siri through your PC's speakers and microphone. Control CarPlay with your mouse and keyboard.

![ChairPlay on Windows: the AltScreen instrument cluster over a map, the CarPlay home screen in the ChairPlay window, and the on-screen car controls](docs/images/chairplay.jpg)

Useful for building and [testing CarPlay apps and navigation without a car](https://chairplay.app/guides/test-carplay-apps-without-a-car/), for demos, or just CarPlay on a desk.

## What you need

- **An iPhone** with CarPlay.
- **A Windows 10 or 11 PC (64-bit)** with Bluetooth and Wi-Fi or Ethernet. A USB Bluetooth adapter works if it supports classic Bluetooth, not only Bluetooth Low Energy.
- **[One router for the PC and the iPhone](https://chairplay.app/troubleshooting/network-requirements/).** Connect the iPhone by Wi-Fi and the PC by Wi-Fi or Ethernet. The network must let devices see each other: most home networks do, guest networks usually don't. It must use WPA2 or no password; WPA3-only networks don't work yet.

With Ethernet, ChairPlay selects a single available adapter automatically and offers a choice when there are several. See [Ethernet setup](docs/ETHERNET.md).

## Get started

[Step-by-step setup guide with screenshots](https://chairplay.app/guides/getting-started/)

1. **Install.** Download the latest `ChairPlay-…-setup.exe` from the [Releases page](https://github.com/NumberOneBot/ChairPlay/releases) and run it. No administrator rights needed. If [Windows SmartScreen](https://chairplay.app/troubleshooting/smartscreen-warning/) warns about an unrecognized app, choose **More info → Run anyway**.
2. **Pair your iPhone** with the PC once, in Windows Settings → Bluetooth & devices, as you would headphones.
3. **Open ChairPlay.** The **Get started** screen checks the firewall, your paired iPhone, and your network connection. The firewall step is omitted when Windows Firewall is off.
4. **Connect.** When the checks are complete, keep your iPhone unlocked and nearby and press **Connect**. Accept the CarPlay prompt on the iPhone. CarPlay comes up.

After that, open ChairPlay with your iPhone unlocked and nearby, and CarPlay starts by itself.

A newer installer updates ChairPlay and keeps your settings, pairing and MFi files. Uninstalling asks whether to delete them too.

**Portable.** `ChairPlay-…-portable.zip` runs without installing: unpack it to a folder you can write to and open `ChairPlay.exe`. Its settings, pairing and logs stay in that folder. To update, close ChairPlay, delete the `app` and `runtime` folders, and unpack the new zip over the old one. After moving the folder, Get started asks for the firewall rule again. The iPhone sees the installed copy and a portable one as two different cars and pairs with each, and only one copy runs at a time.

See the [changelog](CHANGELOG.md) for changes between versions and the [1.2.1 release notes](docs/RELEASE-NOTES-1.2.1.md) for this update.

## Features

- **Connection:** wireless CarPlay with the PC connected over Wi-Fi or [Ethernet](https://chairplay.app/guides/ethernet/).
- **Controls:** mouse, keyboard, gamepad, wheel, and on-screen car controls. Type in CarPlay fields and use global shortcuts while another app has focus. Bind any key, button, or axis to CarPlay's controls on the Input page; with **Global controllers** on, the gamepad and wheel work CarPlay while a game has the focus. See [Controls](#controls).

  ![CarPlay in the ChairPlay window driven by the mouse: the home pages swiped left and right, Google Maps opened, McDonald's searched on CarPlay's keyboard, and a route to one of them](docs/images/carplay-use.webp)

  [Watch it at full frame rate (MP4)](docs/images/carplay-use.mp4)

- **Displays:** customizable [CarPlay layouts and appearance](https://chairplay.app/guides/carplay-display-settings/), plus the [AltScreen](https://chairplay.app/guides/altscreen/) with maps, turn cards, and a HUD for navigation and music. Both screens support H.264/H.265 video with GPU decoding.

  ![The AltScreen HUD: the turn card, lane and gauge demos, then the map with the gauges made small and the GPS car driving off](docs/images/altscreen-hud.webp)

  [Watch it at full frame rate (MP4)](docs/images/altscreen-hud.mp4)

- **Audio:** music, calls, and Siri through your chosen speakers and microphone, with independent volume and buffered music playback. The playing track and its cover show in Windows' media panel, whose buttons control CarPlay.
- **[Calls and notifications](https://chairplay.app/guides/calls-and-messages/):** each incoming call leaves a Windows notification, with **Answer** and **Decline** while it rings. The iPhone's messages (SMS and iMessage) show as Windows notifications over Bluetooth, once you allow them for this PC on the iPhone; other apps' notifications need a Bluetooth LE connection to the iPhone. The CarPlay window's taskbar button flashes on a call or a navigation prompt, and on a notification if you choose, and the window can come to the front. Its title can show the iPhone's battery.
- **[Apple Spatial Audio](https://chairplay.app/guides/audio/#apple-spatial-audio-apac-51):** 5.1 from Apple Music and other supported iPhone apps on ordinary 5.1 speakers, with no Dolby Access or Atmos receiver, or an automatic stereo downmix.
- **[GPS simulation](https://chairplay.app/guides/gps-simulation/)**: set a virtual location and drive with a keyboard, gamepad, or wheel to test navigation, with a speedometer and tachometer in three [styles](docs/images/gauge-styles.png) on the AltScreen. **[USB GPS](https://chairplay.app/guides/usb-gps/)** sets the iPhone's own location over a USB cable, with no 80 km limit, and **[Track playback](https://chairplay.app/guides/gpx-track-playback/)** drives the car along a recorded GPX or VBO trip; two sample tracks come with the app.

  ![Track playback on the AltScreen: George Russell's 2024 Las Vegas GP pole run from the sample tracks, past the grid and through the first turns, with the recording's speed, revs, gear, and pedals on the gauges](docs/images/track-playback.webp)

  [Watch it at full frame rate (MP4)](docs/images/track-playback.mp4)

- **[Integrations](https://chairplay.app/guides/integrations/)** (experimental): another app on this PC can show the CarPlay picture from a shared texture, work CarPlay's controls, switch its car display between CarPlay and the car's own screen, drive the GPS car with its own position, speed, pedals, and steering wheel, and fill the gauges with its telemetry. See [Integrations](docs/INTEGRATIONS.md).

Settings are in the app and in any browser on the PC at http://localhost:7529 (or from the local network when allowed), and save as you change them. Tested on Windows 11 with an iPhone 15 on iOS 18.6 and iOS 27.3.

## Controls

Click to touch, use **Arrow keys** to move the focus, **Enter** or **Space** to select, and **Backspace** or **Esc** to go back. Press **Home** for the home screen, **F** for full screen, **F1** for the settings, or **Ctrl+R** to reconnect. [Gamepad and wheel buttons](https://chairplay.app/guides/keyboard-and-controls/) are bound on the Input page.

<details>
<summary>All keyboard shortcuts</summary>

| Key                                       | Does                                                           |
| ----------------------------------------- | -------------------------------------------------------------- |
| Mouse                                     | touch                                                          |
| F1                                        | open the settings; F1 again returns to CarPlay                 |
| Arrows                                    | tilt the knob: move the focus                                  |
| Tab / Shift+Tab, mouse wheel              | turn the knob                                                  |
| Enter, Space                              | select                                                         |
| Backspace, Esc, mouse back button         | back                                                           |
| Home                                      | home screen                                                    |
| Ctrl+R                                    | reconnect                                                      |
| S                                         | Siri                                                           |
| F2                                        | drive mode: drive the GPS car with the arrows or a gamepad     |
| F3 / F4                                   | answer / end a call                                            |
| F7 / F8 / F9, or the keyboard's media keys | previous track / play or pause / next track                  |
| F10                                       | show or hide the gauges                                        |
| Shift+F10                                 | large or small gauges                                          |
| F11                                       | AltScreen: switch between the HUD and the map                  |
| Shift+F11                                 | AltScreen: move the arrival time and turn card                 |
| F12                                       | save screenshots of CarPlay and the AltScreen                  |
| F                                         | toggle full screen for the focused CarPlay or AltScreen window |
| Ctrl+Up / Ctrl+Down / Ctrl+M              | ChairPlay's volume up / down / mute                            |
| Mouse wheel over the AltScreen, + / −     | zoom the AltScreen map                                         |
| The car button on the CarPlay home screen | open the settings; the CarPlay button or Esc returns           |

</details>

## What's next

- **1.3:** a first version for Linux.
- **1.4 and 1.5:** a first version for macOS, **CouchPlay** for Android TV, and installing with winget, Chocolatey, and Scoop.
- **2.0+:** an AirPlay receiver for music and screen mirroring, USB CarPlay, and Android Auto.

The order can change, and there are no dates. See the [roadmap](ROADMAP.md) for details.

## Support the project

ChairPlay is a hobby project I build and test on real hardware in my spare time. It’s free and fully open source under GPL-3.0, and donations are the only way I earn anything from this work. If it saves you a trip to the car, helps you build CarPlay apps, or makes your desk a little more fun, you can buy me a coffee. Donations buy the time for what's next.

<p align="center">
  <a href="https://www.buymeacoffee.com/alexstrelets"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" width="217"></a>
</p>

## Good to know

- Music uses AAC or, in Buffered mode, APAC for supported spatial content. The **Buffer** row shows **5.1** or **5.1 → stereo** during APAC playback. [Playback settings](docs/SETUP.md#music-playback).
- USB CarPlay and hotspots shared by the PC are not supported.
- Close ChairPlay through its window: after a force-close, the iPhone may ignore new sessions until you turn its Bluetooth off and on.
- To get the iPhone's messages on the PC, allow them once on the iPhone: Settings › Bluetooth, the info button next to this PC. If the switch isn't there, turn the iPhone's Bluetooth off and on while ChairPlay runs. Messages that arrive while ChairPlay is closed aren't shown later.
- Calls work best with headphones. [Speaker echo cancellation](https://chairplay.app/troubleshooting/echo-on-calls/) is experimental and off by default.
- Adjust volume in ChairPlay or Windows; the iPhone's volume buttons do not control CarPlay.

## Report a problem

Open an [issue](https://github.com/NumberOneBot/ChairPlay/issues/new): Application → **[Report a problem](https://chairplay.app/troubleshooting/report-a-problem/)** fills in the version for you. For a connection problem, set **Log level** to **Info** on the Application page, try again, and attach the log: the **Logs** button under **Folders** on that page opens its folder. ChairPlay keeps your Wi-Fi password out of the log, but look it over before sending.

Ideas and fixes are welcome too: see the [roadmap](ROADMAP.md), then open an issue or a pull request, or write to me at [alex.strelets@gmail.com](mailto:alex.strelets@gmail.com).

## Build it yourself

You need JDK 17; the build downloads the rest.

```
git clone --recursive https://github.com/NumberOneBot/ChairPlay.git
cd ChairPlay
gradlew deploy
```

This builds the app into `dist\ChairPlay`. [docs/SETUP.md](docs/SETUP.md) covers the build, every setting, moving to a newer DiPlay, and the git hooks that keep keys out of commits.

## Licence and credits

GPL-3.0, like DiPlay and xcertplay; see [LICENSE](LICENSE). The CarPlay protocol work builds on LIVI, xcertplay, and DiPlay.

ChairPlay is built on [DiPlay](https://github.com/shihabal3amri/DiPlay) by shihabal3amri, a CarPlay receiver for Android car head units, which is based on [xcertplay](https://github.com/shilapi/xcertplay) by shilapi. [LIVI](https://github.com/f-io/LIVI) by f-io provided a foundational CarPlay reference for xcertplay and, through it, DiPlay. ChairPlay is a separate project, not affiliated with their authors.

The HUD's 3D maneuvers and destination flag are LuKa's, from [mib2q-carplay-rgi](https://github.com/luka-dev/mib2q-carplay-rgi) (GPL-3.0 or later); [native/maneuver/README.md](native/maneuver/README.md) lists what was taken and changed. APAC support also builds on LuKa's decoder and CarPlay protocol research in that project. The notices of the bundled libraries are in `THIRD_PARTY_NOTICES` and come with the app.

CarPlay, iPhone, AirPlay and Siri are trademarks of Apple Inc. ChairPlay is not affiliated with Apple. No Apple MFi identity is stored in this repository.
