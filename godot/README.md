# SYBER Ludo — Godot Edition

A complete Ludo game built with the **Godot Engine 4.7.2** (GDScript),
with a Ludo King-style feature set and original SYBER branding/art.
Package `com.syber.ludo.godot`, version 3.0 (code 3) — installs alongside
the older native app, no signature conflict.

## Modes

- **VS Computer** — 2, 3 or 4 players against heuristic AI; choose your colour.
- **Local Multiplayer** — pass-and-play on one phone, Human/AI seats.
- **Online Multiplayer** — quick match against the SYBER Ludo server.
- **Private Room** — create a room, share the 6-character code; friends
  use **Join Room**. Empty seats are played by the computer.

## Features

- Animated home screen (floating tokens/dice), profile chip, level,
  coins/gems wallet (start 1000/10, win +200 offline/local, +500 online).
- Tween-animated dice and token hops, pulsing movable tokens,
  capture particle bursts + screen shake, win confetti, button animations.
- 3 board themes — Classic, Royal Night, Candy.
- Quick chat + emoji reactions with speech bubbles (AI replies offline;
  online chat stored on the server).
- Pause menu (resume/restart/resign/quit), 15-second turn timer with
  auto-roll/auto-move for idle humans offline/local.
- Synthesized sound effects + menu music loop, sound/music/vibration
  toggles, all settings persisted (`user://save.cfg`).
- Online: authoritative server rolls dice and validates moves; quick
  join, private rooms, host start/rematch, resign.

## Rules

Standard Ludo: roll a 6 to leave base, exact roll to finish, captures
send opponents back to base except on star (safe) cells, extra turn for
a 6 / capture / finished token, three sixes in a row loses the turn.
First to bring all 4 tokens home wins. The GDScript engine
(`scripts/ludo_engine.gd`) mirrors the Java engine and Python server.

## Open / run in Godot

1. Install **Godot 4.7.2-stable** (standard, not .NET).
2. Import this folder (`project.godot`) in the Godot project manager.
3. Press Play — main scene is `scenes/main.tscn`, portrait 720×1280,
   GL Compatibility renderer for low-end phones.

Headless tests:

```bash
godot --headless --path . --import
godot --headless --path . --script scripts/test_engine.gd   # rules
godot --headless --path . --script scripts/test_smoke.gd    # gameplay smoke
```

## Export Android APK

Locally: install the 4.7.2 export templates in Godot
(`Editor → Manage Export Templates`), set Java/Android SDK paths in
Editor Settings, then use the **Android** preset in `export_presets.cfg`
(arm64-v8a + armeabi-v7a, immersive, internet permission).

On GitHub: the workflow `.github/workflows/build-godot-apk.yml` builds
the APK headlessly and publishes a `godot-build-N` release. It assumes
this project lives in the repo under `godot/` and needs two repository
secrets (Settings → Secrets and variables → Actions):

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | base64 of your release keystore file |
| `ANDROID_KEYSTORE_PASSWORD` | keystore/key password (alias must be `syberludo`) |

Create a keystore once and keep it safe — every future update must be
signed with the same key or Android will refuse to install it:

```bash
keytool -genkeypair -keystore syberludo.keystore -alias syberludo \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 syberludo.keystore   # paste into ANDROID_KEYSTORE_BASE64
```

## Play online

The game talks to the SYBER Ludo Python server (see the native project's
`server/` folder). Default server URL is pre-filled in Settings; change
it there if the server moves, e.g. `http://YOUR-VPS-IP:8765`.

## Project layout

```
project.godot                  Godot 4.7 project (portrait, GL Compatibility)
export_presets.cfg             Android export preset
icon.png / icon.svg            app icon (original art)
scenes/main.tscn               main scene (UI built in code)
scripts/main.gd                home/setup/board/online/chat/themes
scripts/ludo_engine.gd         pure rules + AI
scripts/test_engine.gd         headless rules test
scripts/test_smoke.gd          headless gameplay smoke test
assets/sounds/*.wav            synthesized SFX + music loop
.github/workflows/             GitHub Actions Godot APK build
```
