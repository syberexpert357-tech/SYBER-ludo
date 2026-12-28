# SYBER Ludo

A complete Ludo game for Android with two modes:

- **Offline vs AI** — you play Red against three computer players with a
  heuristic AI (captures, escapes danger, races tokens home).
- **Online multiplayer** — create a room, share the 6-character code,
  friends join from their phones. Empty seats are played by the computer.
  The included Python server is authoritative: it rolls the dice and
  validates every move.

Native Java, Canvas rendering, no external libraries, no Gradle.

## Project layout

```
AndroidManifest.xml
build.sh                          manual aapt2/javac/d8/apksigner build
res/drawable/ic_launcher.xml
src/com/syber/ludo/
  LudoEngine.java                 pure-Java rules + AI (no Android imports)
  MainActivity.java               UI, board rendering, animations, online client
server/
  server.py                       online game server (Python stdlib only)
  Procfile                        Heroku
  README.md                       server run/deploy instructions
tools/
  validate_board.py               checks the 15x15 board coordinates
  test_server.py                  rules + HTTP flow tests
.github/workflows/build-apk.yml   GitHub Actions APK build + release
```

## Rules

Standard Ludo: roll a 6 to leave base, exact roll to finish, captures send
opponents back to base except on star (safe) cells, extra turn for a 6 /
capture / finished token, three sixes in a row loses the turn. First to
bring all 4 tokens home wins. The Java engine and the Python server
implement identical rules.

## Build the APK

Locally (JDK 17 + Android SDK platform 34, build-tools 34.0.0):

```bash
bash build.sh        # produces SyberLudo.apk (debug signed)
```

On GitHub: push to `main` and the **Build APK** workflow compiles the APK
on a GitHub runner, uploads it as an artifact and publishes it as a
release (`build-N`). Note that GitHub does not let apps create workflow
files, so `.github/workflows/build-apk.yml` must be added once through
the GitHub web UI if the code is pushed via an integration.

## Play online

1. Run the server somewhere reachable — see `server/README.md`
   (VPS: `python3 server.py`, port 8765; or Heroku via the Procfile).
2. In the app, open **Settings (Name / Server)**, set your name and the
   server URL, e.g. `http://YOUR-VPS-IP:8765`.
3. **Create Online Room**, share the code, friends tap
   **Join Online Room**, host taps **Start Game**.

## Tests

```bash
python3 tools/validate_board.py   # board coordinate continuity
python3 tools/test_server.py      # rules tests + full HTTP game flow
```
