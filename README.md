# Diana — Streaming for AYN

🇬🇧 **English** · 🇫🇷 [Français](README.fr.md)

**Turn your AYN handheld into a real games console, with your whole PC library.**

Your games run on your PC, you play them on your handheld.
**And everything happens on its own: the VPN, the gamepads, the game sync with your launcher.**

Diana is an Android app based on [Artemis](https://github.com/ClassicOldSong/moonlight-android),
itself based on [Moonlight](https://github.com/moonlight-stream/moonlight-android).

> Personal project, no support. Tested on one device only: the **AYN Odin 2 Portal**.

![PC screen](docs/captures/en/1-ecran-pc.png)

## Contents

- [The big AYN problems, fixed](#-diana-fixes-the-big-problems-of-ayn-handhelds)
- [Everything is automatic](#-everything-is-automatic)
- [The idea](#the-idea)
- [What Diana adds to Moonlight](#what-diana-adds-to-moonlight)
- [More on AYN handhelds](#more-on-ayn-handhelds)
- [With a launcher: automatic shortcuts](#with-a-launcher-automatic-shortcuts)
- [Installation](#installation)
- [The screens](#the-screens)
- [Playing away from home](#playing-away-from-home)
- [Picture and bitrate](#picture-and-bitrate)
- [In game](#in-game)
- [Limits](#limits)

---

## 🔧 Diana fixes the big problems of AYN handhelds

### 🎮 DualSense Edge: reliable triggers

**The problem:** the handheld creates a copy of the gamepad. **L2 / R2 may respond incorrectly**, and the game
may see one gamepad too many.

**With Diana:** the built-in controls are switched off at the right moment. No more copy,
**the DualSense Edge works normally**, with the real pad as player 1.
This happens when you plug into a TV (HDMI), or, optionally, as soon as a gamepad connects.

### 🔋 Gamepads that never go to sleep

**The problem:** the handheld sleeps, but Bluetooth gamepads **stay on** and drain.

**With Diana:** they **switch off on their own** after the delay you choose
(10 minutes to 1 hour of sleep).

### ✅ Even when the app is closed

**You don't need to open Diana.** These fixes stay active while you play an Android game,
use an emulator or sit on your launcher, and come back on their own after a restart.

*Verified on the AYN Odin 2 Portal.*

---

## ⚡ Everything is automatic

Set it up once. Then **there is nothing left to do**.

| | What you used to do | With Diana, **automatically** |
|---|---|---|
| 🌍 **VPN** | Open an app, turn it on, remember to turn it off | **On as soon as you leave home, off when you leave Diana** |
| 🎮 **Gamepads** | Switch them off by hand, or find them flat | **Disconnected while the handheld sleeps, even with Diana closed** |
| 📺 **TV** | Disable the handheld's controls | **Off when HDMI is plugged, back when unplugged** |
| 📚 **Games in your launcher** | Export every `.art` file one by one | **Synced: new games appear, uninstalled ones disappear** |
| 📶 **Picture and bitrate** | Change settings depending on where you are | **Home or away detected, bitrate measured before launch** |

---

## The idea

Diana is designed first for
[**Vibepollo**](https://github.com/Nonary/Vibepollo) and its
[**Playnite**](https://playnite.link) integration.

| Piece | Its job |
|---|---|
| **Playnite** (PC) | Gathers your games: Steam, Epic, GOG, Ubisoft, emulators… |
| **Vibepollo** (PC) | Takes the games from Playnite and streams them |
| **Diana** (handheld) | Shows your games with their covers and launches them |
| **A launcher**, such as Beacon (handheld) | Puts them next to everything else on the handheld |

**The result:** you install a game on the PC, it shows up on the handheld.

Vibepollo syncs Playnite games according to your settings (recently played, categories,
exclusions). Choose there what you want to see on the handheld.

Diana also works with **Sunshine** and **Apollo**.

---

## What Diana adds to Moonlight

| | Moonlight | Diana |
|---|---|---|
| First setup | Add and pair the PC | **Step-by-step assistant**: PC, code, remote access, picture |
| Home screen | Grid of PCs | **Console-like screen**, with a mosaic of your covers |
| Game list | Grid | **Large covers**, Games / Other tabs |
| Resume a game | From the game list | **"Resume" button on the home screen** |
| Launching | Waiting message | **Launch screen**: cover, progress, players |
| Playing away | Install and turn on a VPN yourself | **VPN turned on and off for you**, per PC |
| Picture settings | One setting to change by hand | **Two settings** (home / away), picked automatically |
| Bitrate | Set by hand | **Measured before each launch** |
| Several gamepads | Numbers assigned automatically | **Enable pads and choose player numbers** |
| Game launchers | No shortcut files | **Shortcuts created and synced for you** |

Diana also keeps what **Artemis** adds (with Apollo or Vibepollo), including the virtual display
matching your screen, OTP pairing, server commands and clipboard sync.

**Nothing extra to install on the PC** besides Vibepollo, Apollo or Sunshine.

---

## More on AYN handhelds

- Everything works with the buttons, no need to touch the screen.
- Full screen, with Wi-Fi (or cable) and battery shown.
- Shortcut to the Bluetooth settings.
- Enable or disable each gamepad and choose its player number.
- When the TV is unplugged, the built-in controls come back in Xbox mode.

![Gamepad window](docs/captures/en/7-manettes.png)

---

## With a launcher: automatic shortcuts

**Your PC games sync with your launcher on their own.** No export, no list to maintain.

A launcher such as **Beacon** shows all your games in one place. To add your PC games, it needs
one `.art` file per game.

| By hand | With Diana |
|---|---|
| Export each game, one at a time | **All files created at once** |
| Start again for every new game | **The new game appears on its own** |
| Uninstalled games stay listed | **Their shortcut is deleted** |

- PC games, Android games and emulators **in the same menu**.
- **One press** from the launcher: Diana opens, handles the network and starts the game.

**Setup:**

1. In Diana: **Settings → Launcher files folder**, choose a folder.
2. Open **My games**: the `.art` files are created.
3. In your launcher, add that folder and pick Diana to open these files.

The sync happens when Diana refreshes the game list. Desktop, Steam Big Picture and other entries
that are not games are left out. Files of another PC and other files in the folder are not touched.

---

## Installation

**On the PC**

1. Install [Vibepollo](https://github.com/Nonary/Vibepollo) (or Apollo, or Sunshine).
2. For your whole library: install [Playnite](https://playnite.link) and turn on its
   integration in Vibepollo.

**On the handheld** (Android 7 or later)

1. Download the APK from the **Releases** page.
2. Open it and allow the installation.
3. Open **Diana**: the assistant starts.

Diana installs alongside Moonlight and Artemis without replacing them.

**This is a beta.** When a newer release is published here, an update button appears in the app.

![Assistant](docs/captures/en/2-assistant.png)

---

## The screens

### PCs

- PC status: online, off, at home or away.
- **Resume** a game left open.
- **Wake** a sleeping PC (Wake-on-LAN, if the PC allows it).
- **Favourite PC**: its games open straight away.
- **⋯** menu: favourite, VPN, wallpaper, details, delete.

### Games

- **A** starts, **X** or **Y** opens the options, **L1 / R1** switches tabs.
- The running game comes first.

![Games](docs/captures/en/3-jeux.png)

### Launch

The gamepad that starts the game is **player 1**.

![Launch screen](docs/captures/en/4-lancement.png)

---

## Playing away from home

**You never have to touch the VPN.** Choose it once **for each PC**: Diana turns it on when you
are no longer at home, and off when you leave the app.

| VPN | What you need |
|---|---|
| **WireGuard**, built into Diana | A `.conf` file created by your router |
| **Tailscale** (recent addition, not proven yet) | The Tailscale app on the PC and the handheld, same account |

![VPN choice](docs/captures/en/5-vpn.png)

---

## Picture and bitrate

- One setting **at home**, another **away**.
- 720p to 2160p (4K), 60 or 120 frames per second.
- Fixed bitrate up to 300 Mbit/s, or **automatic**, with an adjustable safety margin.
- **10-bit** option, separate from HDR.

![Picture and bitrate](docs/captures/en/6-image.png)

---

## In game

**L1 + R1 + Start + Select** (or the back gesture) opens the menu:

| Choice | Effect |
|---|---|
| Disconnect | The game stays open on the PC |
| Quit session | The game is closed |
| Options | Quick settings |
| Cancel | Back to the game |

---

## Limits

- Tested on the **AYN Odin 2 Portal** only.
- The gamepad features rely on an AYN system service: they do nothing on other devices, and are
  not verified on other AYN handhelds.
- Languages: English, French, Spanish, German, Italian.
- No warranty, no support.

## Build

    git submodule update --init --recursive
    ./gradlew assembleNonRoot_gameDebug

## Licence and credits

GPL-3, like [Moonlight](https://github.com/moonlight-stream/moonlight-android)
and [Artemis](https://github.com/ClassicOldSong/moonlight-android), whose code Diana builds on.

Screenshots are drawn by the app itself, with example PCs.
Game covers and names belong to their publishers.
