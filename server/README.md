# SYBER Ludo Server

Authoritative online-multiplayer server for the SYBER Ludo Android app.
Python 3 standard library only — no `pip install` needed anywhere.

## Run locally / on a VPS

```bash
cd server
python3 server.py            # listens on port 8765
PORT=9000 python3 server.py  # or pick a port
```

Check it is alive:

```bash
curl http://localhost:8765/
# {"ok": true, "service": "SYBER Ludo server", "rooms": 0}
```

Then in the app open **Settings (Name / Server)** and set the server URL,
for example `http://YOUR-VPS-IP:8765`. The app allows cleartext HTTP so a
plain VPS address works for testing; put it behind HTTPS (e.g. nginx +
Let's Encrypt, or a Cloudflare tunnel) for production.

Open the port in your firewall if needed:

```bash
ufw allow 8765/tcp
```

## Run as a systemd service (VPS)

Create `/etc/systemd/system/syber-ludo.service`:

```ini
[Unit]
Description=SYBER Ludo game server
After=network.target

[Service]
WorkingDirectory=/root/syber-ludo/server
ExecStart=/usr/bin/python3 server.py
Environment=PORT=8765
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
```

```bash
systemctl daemon-reload
systemctl enable --now syber-ludo
systemctl status syber-ludo
```

## Deploy on Heroku

The `Procfile` is included and the server reads Heroku's `$PORT`:

```bash
cd server
heroku create syber-ludo-server
git init && git add . && git commit -m "SYBER Ludo server"
git push heroku main
```

Then set the app server URL to `https://syber-ludo-server.herokuapp.com`
(your actual app URL). Note: Heroku dynos sleep/restart and rooms are kept
in memory, so a restart ends running games. A small VPS is the better home.

## API

All request/response bodies are JSON.

| Method | Path | Body | Result |
| --- | --- | --- | --- |
| GET | `/` | – | health check |
| POST | `/rooms` | `{name}` | `{code, playerId, seat, state}` |
| POST | `/rooms/{code}/join` | `{name}` | `{code, playerId, seat, state}` |
| POST | `/rooms/{code}/start` | `{playerId}` | host only; empty seats become computer players |
| POST | `/rooms/{code}/roll` | `{playerId}` | server rolls the dice |
| POST | `/rooms/{code}/move` | `{playerId, token}` | token index 0..3 |
| GET | `/rooms/{code}?playerId=...` | – | full state; poll about once a second |

State includes `players`, `tokens`, `turn`, `dice`, `phase`
(`lobby`/`roll`/`move`/`pass`/`finished`), `movable`, `winner`, `log`,
`version`, `started`, `hostSeat` and `yourSeat`.

Rooms live in memory and expire after 6 hours without activity.
