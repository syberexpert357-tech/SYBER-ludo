# SYBER Ludo

A complete Ludo game for Android (v2.0) with a Ludo King-style feature
set and original SYBER branding/art. Native Java, Canvas rendering, no
external libraries, no Gradle.

## Modes

- **VS Computer** — 2, 3 or 4 players against heuristic AI (captures,
  escapes danger, races tokens home). Tap a row on the setup screen to
  choose your colour. 2P is opposite seats (e.g. Red vs Yellow).
- **Local Multiplayer** — pass-and-play on one phone, 2–4 players, each
  seat can be Human or AI, names are editable.
- **Online Multiplayer** — quick match: joins a waiting public room or
  creates one.
- **Private Room** — create a room and share the 6-character code;
  friends use **Join Room**. Empty seats are played by the computer.

The included Python server is authoritative for online play: it rolls
the dice and validates every move.

## v2 features

- Home screen with profile chip (name + level), coins and gems wallet
  (starts at 1000 coins / 10 gems; win +200 coins offline/local,
  +500 online), mode cards, How to Play.
- Match setup: player count 2/3/4, colour choice, Human/AI seats.
- 3 board themes — Classic, Royal Night, Candy — in Settings.
- Pause menu (resume, restart, sound/music/vibration toggles, resign,
  quit), 15-second turn timer ring/bar with auto-roll/auto-move for
  idle humans in offline/local games.
- Capture burst particles + screen shake, token hop animation, dice
  animation, win confetti + reward screen, sound effects, soft menu
  music, vibration on capture / your turn.
- Quick chat + emoji reactions with speech bubbles. AI replies offline;
  online chat is stored on the server (last 20 messages per room).
- Online: private/public rooms, quick join, host rematch after a game,
  resign (seat becomes AI; last remaining human wins).
- Settings: profile name, server URL, theme, sound, music, vibration —
  all persisted.

## Project layout

```
AndroidManifest.xml               versionCode 2, versionName 2.0
build.sh                          manual aapt2/javac/d8/apksigner build
res/drawable/ic_launcher.xml
src/com/syber/ludo/
  LudoEngine.java                 pure-Java rules + AI (no Android imports)
  MainActivity.java               UI, board rendering, animations, online client
server/
  server.py                       online game server (Python stdlib only)
  Procfile                        Heroku
  README.md                       server run/deploy instructions + API
tools/
  validate_board.py               checks the 15x15 board coordinates
  test_server.py                  rules + chat/quick/rematch/resign + HTTP tests
.github/workflows/build-apk.yml   GitHub Actions APK build + release
```

## Rules

Standard Ludo: roll a 6 to leave base, exact roll to finish, captures
send opponents back to base except on star (safe) cells, extra turn for
a 6 / capture / finished token, three sixes in a row loses the turn.
First to bring all 4 tokens home wins. The Java engine and the Python
server implement identical rules.

## Build the APK

Locally (JDK 17 + Android SDK platform 34, build-tools 34.0.0):

```bash
bash build.sh        # produces SyberLudo.apk (debug signed)
```

On GitHub: push to `main` and the **Build APK** workflow compiles the
APK on a GitHub runner, uploads it as an artifact and publishes it as a
release (`build-N`). Note that GitHub does not let apps create workflow
files, so `.github/workflows/build-apk.yml` must be added once through
the GitHub web UI if the code is pushed via an integration.

## Play online

1. Run the server somewhere reachable — see `server/README.md`
   (VPS: `python3 server.py`, port 8765; or Heroku via the Procfile).
   The server must be the v2 `server.py` for quick join, chat,
   rematch and resign.
2. In the app, open **Settings**, set your name and the server URL,
   e.g. `http://YOUR-VPS-IP:8765`.
3. **Online Multiplayer** for a quick match, or **Private Room** to
   create a room and share the code. Host taps **Start Game**.

## Tests

```bash
python3 tools/validate_board.py   # board coordinate continuity
python3 tools/test_server.py      # 70 checks: rules, v2 features, HTTP flow
```
