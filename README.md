# Diana — PC Game Streaming

🇬🇧 **English** · 🇫🇷 [Français](README.fr.md)

**Your PC games on Android, like on a real console.**
**And on an AYN handheld, extra features.**

![PC screen](docs/captures/en/1-ecran-pc.png)

Diana is an Android app based on [Artemis](https://github.com/ClassicOldSong/moonlight-android)
and [Moonlight](https://github.com/moonlight-stream/moonlight-android): the game runs on your PC, you play on the handheld.

| | Any Android (7 or later) | Extra on AYN |
|---|---|---|
| **Features** | Streaming, automatic bitrate, VPN, launcher shortcuts, gamepad choice | Bluetooth gamepads switched off during sleep, DualSense Edge fix |

> **Beta, looking for testers.** Tested on the **AYN Odin 2 Portal** only. Feedback is welcome in the [Issues](../../issues) tab: what works, what breaks, on which device.

## 📶 Automatic bitrate: nothing left to manage

**No more profiles to prepare, no more quality settings to juggle.**

Before each game, Diana does it all:

1. it sees whether you are **at home or away**;
2. it **turns on the VPN** if needed;
3. it **measures your connection**;
4. it **sets the bitrate** and starts the game.

Living room Wi-Fi, hotel or phone hotspot: you press **A**, that's it.
You pick the resolution once for home and once for away, and never go back to it.

**Auto** bitrate is already on for playing away. For home, switch it to Auto once (it starts at a fixed 100 Mbit/s).

## Moonlight or Diana?

| | Moonlight | Diana |
|---|---|---|
| **Bitrate** | Set by hand | **Measured and set before each game** |
| **Home / away** | You change the settings | **Detected for you** |
| **VPN** | Another app to turn on and off | **Handled by Diana** |
| **First setup** | You add and pair the PC | **An assistant guides you** |
| **Home screen and games** | Grids | **Console-like screen**, Resume button |
| **Gamepads** | Numbers assigned automatically | **Your choice**, and AYN problems fixed |
| **Launcher** | No shortcuts | **Created and synced for you** |

Diana is built from [Artemis](https://github.com/ClassicOldSong/moonlight-android), an enhanced version of Moonlight, and keeps what it adds, including the virtual display (with Apollo or Vibepollo).

## 🔧 Extra on AYN

### While streaming: the DualSense Edge

The handheld creates a copy of the gamepad, and **L2 / R2 may respond incorrectly**. While you play with Diana, the built-in controls are switched off when you plug into a TV (or, optionally, when a gamepad connects).

### All the time: gamepads that sleep

Bluetooth gamepads stay on while the handheld sleeps. With Diana they **switch off after 10 minutes to 1 hour of sleep**, your choice, **even when Diana is closed** (Android game, emulator, launcher).

## ⚡ The rest is automatic

- **VPN:** on when you leave home, off when you leave Diana. WireGuard is built in; Tailscale is possible (not proven yet).
- **Wallpapers:** a wall of your own game covers, the Diana landscape, plain dark, or one of your pictures.
- **Launcher:** one shortcut per game, created and deleted for you. Each PC can have its own folder (**gear on its games screen → Shortcuts folder**). Your PC games sit with everything else, for instance in Beacon.

## 🎮 The recipe

**Playnite** gathers your games → **Vibepollo** streams them → **Diana** shows and launches them.

1. **On the PC:** install [Vibepollo](https://github.com/Nonary/Vibepollo) and [Playnite](https://playnite.link), then turn on the Playnite integration. Vibepollo picks the games to send according to your settings (recently played, categories, exclusions).
2. **On the handheld:** install the APK from the **Releases** page, open Diana and follow the assistant.
3. **For your launcher:** in **Settings → Launcher files folder**, choose a folder, open **My games**, then add that folder to the launcher.

Diana also works with Sunshine or Apollo, without Playnite.

## The screens

### PCs (screenshot at the top)

The chosen PC in large, with its status: online or off, at home or away. If a game was left open, its cover and a **Resume** button appear. The **⋯** menu holds the favourite PC, **renaming**, the VPN, the details, deleting and waking a sleeping PC. The gear on this screen holds the app settings; the gear on the **games** screen opens all the streaming settings, in tabs (picture, sound, gamepads, in game, touch and keyboard, advanced). Sound, virtual display, display mode, codec, VPN and shortcuts folder are specific to each PC.

### Adding a PC

The assistant goes step by step: pick the computer, type the code on the PC, choose remote access, then picture quality.

![Assistant](docs/captures/en/2-assistant.png)

### Games

Covers on one row, the running game first. **A** starts, **X** opens the options, **LB / RB** (L1 / R1) switches between games and other apps. The buttons shown on screen automatically follow the gamepad: Xbox, PlayStation or Switch. Everything starts in Games: a long press moves an entry to Other (no launcher shortcut), or back.

![Games](docs/captures/en/3-jeux.png)

### Launch

Cover, progress, network, quality, bitrate and players. The gamepad that starts the game is **player 1**.

![Launch](docs/captures/en/4-lancement.png)

### VPN of a PC

Each PC has its own. The list only shows the VPNs that are set up; **Add a VPN** offers a WireGuard file from your router, or Tailscale (installed on the PC and the console) with the PC's Tailscale address.

![VPN choice](docs/captures/en/5-vpn.png)

### Picture and bitrate

Two sets of settings, home and away: 720p to 4K, 60 or 120 frames per second, fixed bitrate or **Auto**, 10-bit option.

![Picture and bitrate](docs/captures/en/6-image.png)

### Gamepads

The same group sits at the top of every page: gamepads, Bluetooth, network, battery. Touch the gamepad icon: each gamepad can be enabled or disabled, with its player number, and its **gear** changes its button shortcuts. **Sleep and cut-off** (AYN) holds the switch-off delay and the TV option.

![Gamepads](docs/captures/en/7-manettes.png)

## 🌍 Languages (22)

🇬🇧 English · 🇫🇷 Français · 🇪🇸 Español · 🇩🇪 Deutsch · 🇮🇹 Italiano · 🇵🇹 Português (Brasil) · 🇳🇱 Nederlands · 🇸🇪 Svenska · 🇳🇴 Norsk · 🇨🇿 Čeština · 🇭🇺 Magyar · 🇷🇴 Română · 🇬🇷 Ελληνικά · 🇷🇺 Русский · 🇺🇦 Українська · 🇮🇱 עברית · 🇯🇵 日本語 · 🇰🇷 한국어 · 🇨🇳 简体中文 · 🇹🇼 繁體中文 · 🇻🇳 Tiếng Việt · 🇮🇩 Bahasa Indonesia

Pick the language in the settings (or follow the device). Apart from English and French, the translations have not been proofread by native speakers: corrections are welcome. In some languages, a few settings inherited from Artemis are still in English.

## In game

**L1 + R1 + Start + Select** opens the menu: continue playing, disconnect (the game stays open), close the game, options. You can set your own shortcuts for each type of gamepad.

## If it crashes

At the next start, Diana offers to share a log file. **Nothing is sent on its own**: you choose where it goes, for instance attached to an [Issue](../../issues). PC names, addresses and e-mails are masked first.

## Good to know

- The AYN features do nothing on other devices.
- New versions published here are offered in the app.
- Personal project, no support or warranty.

## Licence

GPL-3, like Moonlight and Artemis. Build: `git submodule update --init --recursive`, then `./gradlew assembleNonRoot_gameDebug`.

Screenshots are drawn by the app, with example PCs. Game covers and names belong to their publishers.
