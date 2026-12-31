# Diana — Streaming for AYN

🇬🇧 **English** · 🇫🇷 [Français](README.fr.md)

**Turn your AYN handheld into a real console, with your PC games.**

![PC screen](docs/captures/en/1-ecran-pc.png)

Diana is an Android app based on [Artemis](https://github.com/ClassicOldSong/moonlight-android)
and [Moonlight](https://github.com/moonlight-stream/moonlight-android): the game runs on your PC, you play on the handheld.

> Beta, tested on the **AYN Odin 2 Portal** only.

## Artemis or Diana?

**Artemis is an excellent streaming client for any device: it gives you the settings.
Diana starts from it to turn an AYN handheld into a games console: it handles the settings for you.**

| | Artemis | Diana |
|---|---|---|
| **Goal** | Stream your PC to an Android device | Play as on a console |
| **Devices** | Any Android device | Designed for AYN |
| **Picture settings** | Profiles you prepare and pick | Home or away, picked for you |
| **Around the game** (VPN, gamepads, launcher) | Yours to manage | Handled by the app |

If you want to fine-tune everything, or don't own an AYN handheld, Artemis is a very good choice.

## 🔧 AYN problems fixed

These fixes work **even when Diana is closed** (Android game, emulator, launcher).

| The problem | With Diana |
|---|---|
| **DualSense Edge:** the handheld creates a copy of it, and L2 / R2 may respond incorrectly | The built-in controls are switched off when you plug into a TV (or, optionally, when a gamepad connects) |
| **Bluetooth gamepads** staying on while the handheld sleeps | They switch off after 10 minutes to 1 hour of sleep, your choice |

## ⚡ The rest is automatic

- **VPN:** on when you leave home, off when you leave Diana. WireGuard is built in; Tailscale is possible (not proven yet).
- **Launcher:** one shortcut per game, created and deleted for you. Your PC games sit with everything else, for instance in Beacon.
- **Picture:** one setting at home, another away, and a bitrate measured before each launch.

## 🎮 The recipe

**Playnite** gathers your games → **Vibepollo** streams them → **Diana** shows and launches them.

1. **On the PC:** install [Vibepollo](https://github.com/Nonary/Vibepollo) and [Playnite](https://playnite.link), then turn on the Playnite integration. Vibepollo picks the games to send according to your settings (recently played, categories, exclusions).
2. **On the handheld:** install the APK from the **Releases** page, open Diana and follow the assistant.
3. **For your launcher:** in **Settings → Launcher files folder**, choose a folder, open **My games**, then add that folder to the launcher.

Diana also works with Sunshine or Apollo, without Playnite.

## What changes compared to Moonlight

Besides the above:

- an assistant to add a PC;
- a console-like home screen, with large covers and a **Resume** button;
- a launch screen showing progress and players;
- a choice of active gamepads and their player numbers;
- and it keeps what Artemis adds, including the virtual display (with Apollo or Vibepollo).

## The screens

### PCs (screenshot at the top)

The chosen PC in large, with its status: online or off, at home or away. If a game was left open, its cover and a **Resume** button appear. The **⋯** menu holds the favourite PC, the VPN, the wallpaper and waking a sleeping PC.

### Adding a PC

The assistant goes step by step: pick the computer, type the code on the PC, choose remote access, then picture quality.

![Assistant](docs/captures/en/2-assistant.png)

### Games

Covers on one row, the running game first. **A** starts, **X** or **Y** opens the options, **L1 / R1** switches between games and other apps.

![Games](docs/captures/en/3-jeux.png)

### Launch

Cover, progress, network, quality, bitrate and players. The gamepad that starts the game is **player 1**.

![Launch](docs/captures/en/4-lancement.png)

### VPN of a PC

Each PC has its own: none, a WireGuard file from your router, or Tailscale (installed on the PC and the handheld).

![VPN choice](docs/captures/en/5-vpn.png)

### Picture and bitrate

Two sets of settings, home and away: 720p to 4K, 60 or 120 frames per second, fixed bitrate or **Auto**, 10-bit option.

![Picture and bitrate](docs/captures/en/6-image.png)

### Gamepads

Each gamepad can be enabled or disabled, with its player number. The **Settings** button holds the switch-off delay and the TV option.

![Gamepads](docs/captures/en/7-manettes.png)

## In game

**L1 + R1 + Start + Select** opens the menu: disconnect (the game stays open), quit session (the game closes), options, cancel.

## Good to know

- Android 7 or later. The AYN fixes do nothing on other devices and are not verified on other AYN handhelds.
- New versions published here are offered in the app.
- English, French, Spanish, German, Italian.
- Personal project, no support or warranty.

## Licence

GPL-3, like Moonlight and Artemis. Build: `git submodule update --init --recursive`, then `./gradlew assembleNonRoot_gameDebug`.

Screenshots are drawn by the app, with example PCs. Game covers and names belong to their publishers.
