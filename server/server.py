#!/usr/bin/env python3
"""SYBER Ludo online game server.

Python 3 standard library only - no pip dependencies, so it runs on any
VPS or on Heroku as-is:

    python3 server.py            # listens on $PORT or 8765

The server is authoritative: it rolls the dice, validates every move
with the same rules as the Android LudoEngine, and plays AI turns for
empty seats automatically.

API (JSON):
    GET  /                              health check
    POST /rooms            {name, private}  create room -> {code, playerId, seat, state}
    POST /rooms/quick      {name}       join a waiting public room, else create one
    POST /rooms/{code}/join   {name}    join room by code -> {code, playerId, seat, state}
    POST /rooms/{code}/start  {playerId}  host starts; empty seats become AI
    POST /rooms/{code}/roll   {playerId}  roll dice for your seat
    POST /rooms/{code}/move   {playerId, token}
    POST /rooms/{code}/chat   {playerId, text}  quick chat / emoji (max 60 chars)
    POST /rooms/{code}/rematch {playerId} host resets a finished game to the lobby
    POST /rooms/{code}/resign {playerId}  your seat becomes AI-controlled
    GET  /rooms/{code}?playerId=...     full game state (poll this)
"""

import json
import os
import random
import string
import threading
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

# ---------------------------------------------------------------- rules
# Keep in sync with src/com/syber/ludo/LudoEngine.java

PLAYER_NAMES = ["Red", "Green", "Yellow", "Blue"]
START_OFFSET = [0, 13, 26, 39]
SAFE_CELLS = {0, 8, 13, 21, 26, 34, 39, 47}
BASE = -1
FINISHED = 56

PHASE_LOBBY = "lobby"
PHASE_ROLL = "roll"
PHASE_MOVE = "move"
PHASE_PASS = "pass"
PHASE_FINISHED = "finished"

AI_NAMES = ["Computer Green", "Computer Yellow", "Computer Blue"]


def absolute_cell(player, progress):
    if progress < 0 or progress > 50:
        return -1
    return (START_OFFSET[player] + progress) % 52


def can_move(tokens, player, token, dice):
    progress = tokens[player][token]
    if progress == FINISHED:
        return False
    if progress == BASE:
        return dice == 6
    return progress + dice <= FINISHED


def legal_moves(tokens, player, dice):
    return [t for t in range(4) if can_move(tokens, player, t, dice)]


def is_threatened(tokens, player, cell):
    for p in range(4):
        if p == player:
            continue
        for t in range(4):
            opp = absolute_cell(p, tokens[p][t])
            if opp < 0:
                continue
            distance = (cell - opp) % 52
            if 1 <= distance <= 6:
                return True
    return False


def score_move(tokens, player, token, dice):
    frm = tokens[player][token]
    to = 0 if frm == BASE else frm + dice
    score = float(to)
    if frm == BASE:
        score += 55
    if to == FINISHED:
        score += 90
    if to >= 51 and 0 <= frm < 51:
        score += 25
    to_cell = absolute_cell(player, to)
    if to_cell >= 0:
        if to_cell in SAFE_CELLS:
            score += 35
        else:
            victims = sum(
                1 for p in range(4) if p != player
                for t in range(4) if absolute_cell(p, tokens[p][t]) == to_cell
            )
            if victims:
                score += 70 + victims * 10
            if is_threatened(tokens, player, to_cell):
                score -= 18
    from_cell = absolute_cell(player, frm)
    if from_cell >= 0 and from_cell not in SAFE_CELLS \
            and is_threatened(tokens, player, from_cell):
        score += 30
    return score


def choose_ai_move(tokens, player, dice, rng):
    moves = legal_moves(tokens, player, dice)
    if not moves:
        return -1
    return max(moves, key=lambda t: score_move(tokens, player, t, dice)
               + rng.random() * 4.0)


# ---------------------------------------------------------------- rooms

class Room:
    def __init__(self, code, private=False):
        self.code = code
        self.private = bool(private)
        self.lock = threading.RLock()
        self.created_at = time.time()
        self.updated_at = time.time()
        # seat -> {"name", "type": "human"|"ai"|"empty", "playerId", "resigned"}
        self.players = [{"name": "", "type": "empty", "playerId": None,
                         "resigned": False}
                        for _ in range(4)]
        self.chat = []        # last 20 {id, seat, name, text, ts}
        self.chat_seq = 0
        self.host_seat = 0
        self.started = False
        self.tokens = [[BASE] * 4 for _ in range(4)]
        self.turn = 0
        self.dice = 0
        self.phase = PHASE_LOBBY
        self.winner = -1
        self.consecutive_sixes = 0
        self.log = []
        self.version = 0
        self.next_action_at = 0.0  # when the server should act (AI / pass)
        self.rng = random.Random()

    # -- helpers ------------------------------------------------------
    def add_log(self, message):
        self.log.append(message)
        self.log = self.log[-30:]

    def touch(self):
        self.version += 1
        self.updated_at = time.time()

    def seat_of(self, player_id):
        for seat, player in enumerate(self.players):
            if player["playerId"] and player["playerId"] == player_id:
                return seat
        return -1

    def display_name(self, seat):
        name = self.players[seat]["name"].strip()
        return name if name else PLAYER_NAMES[seat]

    def movable(self):
        if self.phase != PHASE_MOVE:
            return []
        return legal_moves(self.tokens, self.turn, self.dice)

    def state(self, player_id=None):
        return {
            "code": self.code,
            "private": self.private,
            "started": self.started,
            "players": [{"name": p["name"], "seat": i, "type": p["type"],
                         "color": PLAYER_NAMES[i],
                         "resigned": bool(p.get("resigned"))}
                        for i, p in enumerate(self.players)],
            "hostSeat": self.host_seat,
            "yourSeat": self.seat_of(player_id) if player_id else -1,
            "tokens": [row[:] for row in self.tokens],
            "turn": self.turn,
            "dice": self.dice,
            "phase": self.phase,
            "movable": self.movable(),
            "winner": self.winner,
            "log": self.log[-12:],
            "chat": [dict(m) for m in self.chat[-20:]],
            "version": self.version,
        }

    # -- game flow (call with self.lock held) -------------------------
    def start_game(self):
        for seat in range(4):
            if self.players[seat]["type"] == "empty":
                self.players[seat] = {
                    "name": "Computer " + PLAYER_NAMES[seat],
                    "type": "ai",
                    "playerId": None,
                    "resigned": False,
                }
            else:
                self.players[seat]["resigned"] = False
        self.started = True
        self.tokens = [[BASE] * 4 for _ in range(4)]
        self.turn = 0
        self.dice = 0
        self.phase = PHASE_ROLL
        self.winner = -1
        self.consecutive_sixes = 0
        self.add_log("Game started. %s to roll." % self.display_name(0))
        self.schedule_server_action()
        self.touch()

    def schedule_server_action(self):
        """Set when the background thread should act for AI/pass phases."""
        if not self.started or self.winner != -1:
            self.next_action_at = 0.0
            return
        if self.phase == PHASE_PASS:
            self.next_action_at = time.time() + 1.4
        elif self.players[self.turn]["type"] == "ai" \
                and self.phase in (PHASE_ROLL, PHASE_MOVE):
            self.next_action_at = time.time() + 1.1
        else:
            self.next_action_at = 0.0

    def do_roll(self, forced_value=None):
        """Roll for self.turn. Returns error string or None."""
        if not self.started or self.winner != -1:
            return "Game is not running"
        if self.phase != PHASE_ROLL:
            return "Not the roll phase"
        value = forced_value if forced_value else self.rng.randint(1, 6)
        self.dice = value
        name = self.display_name(self.turn)
        if value == 6:
            self.consecutive_sixes += 1
        else:
            self.consecutive_sixes = 0
        if self.consecutive_sixes >= 3:
            self.phase = PHASE_PASS
            self.add_log("%s rolled three sixes - turn lost." % name)
        elif not legal_moves(self.tokens, self.turn, value):
            self.phase = PHASE_PASS
            self.add_log("%s rolled %d - no move." % (name, value))
        else:
            self.phase = PHASE_MOVE
            self.add_log("%s rolled %d." % (name, value))
        self.schedule_server_action()
        self.touch()
        return None

    def do_move(self, token):
        """Move a token for self.turn. Returns error string or None."""
        if not self.started or self.winner != -1:
            return "Game is not running"
        if self.phase != PHASE_MOVE:
            return "Not the move phase"
        if not isinstance(token, int) or token < 0 or token > 3:
            return "Invalid token"
        if not can_move(self.tokens, self.turn, token, self.dice):
            return "That token cannot move"

        player = self.turn
        name = self.display_name(player)
        frm = self.tokens[player][token]
        to = 0 if frm == BASE else frm + self.dice
        self.tokens[player][token] = to
        finished_token = (to == FINISHED)

        captured = 0
        cell = absolute_cell(player, to)
        if cell >= 0 and cell not in SAFE_CELLS:
            for p in range(4):
                if p == player:
                    continue
                for t in range(4):
                    if absolute_cell(p, self.tokens[p][t]) == cell:
                        self.tokens[p][t] = BASE
                        captured += 1

        if all(v == FINISHED for v in self.tokens[player]):
            self.winner = player
            self.phase = PHASE_FINISHED
            self.add_log("%s wins the game!" % name)
            self.schedule_server_action()
            self.touch()
            return None

        if captured:
            self.add_log("%s captured %d token%s." %
                         (name, captured, "" if captured == 1 else "s"))
        elif finished_token:
            self.add_log("%s brought a token home." % name)
        elif frm == BASE:
            self.add_log("%s entered a token." % name)

        extra_turn = self.dice == 6 or captured > 0 or finished_token
        if extra_turn:
            self.add_log("%s rolls again." % name)
        else:
            self.consecutive_sixes = 0
            self.turn = (self.turn + 1) % 4
        self.phase = PHASE_ROLL
        self.schedule_server_action()
        self.touch()
        return None

    def do_pass(self):
        if self.phase != PHASE_PASS:
            return
        self.consecutive_sixes = 0
        self.turn = (self.turn + 1) % 4
        self.phase = PHASE_ROLL
        self.schedule_server_action()
        self.touch()

    def server_step(self):
        """One automatic action (AI turn or delayed pass). Lock held."""
        if not self.started or self.winner != -1:
            return
        if self.phase == PHASE_PASS:
            self.do_pass()
        elif self.players[self.turn]["type"] == "ai":
            if self.phase == PHASE_ROLL:
                self.do_roll()
            elif self.phase == PHASE_MOVE:
                token = choose_ai_move(self.tokens, self.turn, self.dice, self.rng)
                if token >= 0:
                    self.do_move(token)
                else:  # should not happen, but never wedge the room
                    self.phase = PHASE_PASS
                    self.schedule_server_action()
                    self.touch()

    # -- chat / rematch / resign (call with self.lock held) -----------
    def add_chat(self, seat, text):
        """Append a sanitized chat message. Returns error string or None."""
        if seat < 0 or seat > 3:
            return "You are not in this room"
        cleaned = "".join(ch for ch in str(text or "")
                          if ch == " " or ord(ch) >= 32)
        cleaned = " ".join(cleaned.split())[:60].strip()
        if not cleaned:
            return "Message is empty"
        self.chat_seq += 1
        self.chat.append({
            "id": self.chat_seq,
            "seat": seat,
            "name": self.display_name(seat),
            "text": cleaned,
            "ts": int(time.time() * 1000),
        })
        self.chat = self.chat[-20:]
        self.touch()
        return None

    def leader_seat(self, exclude=-1):
        """Seat closest to winning (finished tokens, then total progress)."""
        best_seat = -1
        best_score = -10 ** 9
        for seat in range(4):
            if seat == exclude:
                continue
            finished = sum(1 for v in self.tokens[seat] if v == FINISHED)
            progress = sum(max(v, 0) for v in self.tokens[seat])
            score = finished * 1000 + progress
            if score > best_score:
                best_score = score
                best_seat = seat
        return best_seat

    def do_resign(self, seat):
        """Resign a seat. In the lobby the seat empties and the host role
        moves on; in a running game the seat becomes AI-controlled, and
        if only one human remains that human wins immediately.
        Returns error string or None."""
        if seat < 0 or seat > 3:
            return "You are not in this room"
        player = self.players[seat]
        if player["type"] != "human":
            return "You have already resigned"
        name = self.display_name(seat)

        if not self.started:
            self.players[seat] = {"name": "", "type": "empty",
                                  "playerId": None, "resigned": False}
            if seat == self.host_seat:
                humans = [s for s in range(4)
                          if self.players[s]["type"] == "human"]
                self.host_seat = humans[0] if humans else 0
            self.add_log("%s left the room." % name)
            self.touch()
            return None

        if self.winner != -1:
            return "The game is already finished"
        player["type"] = "ai"
        player["resigned"] = True
        self.add_log("%s resigned - the computer takes over %s." %
                     (name, PLAYER_NAMES[seat]))

        humans = [s for s in range(4) if self.players[s]["type"] == "human"]
        if len(humans) == 1:
            self.winner = humans[0]
            self.phase = PHASE_FINISHED
            self.add_log("%s wins the game!" % self.display_name(self.winner))
        elif not humans:
            self.winner = self.leader_seat(exclude=seat)
            self.phase = PHASE_FINISHED
            self.add_log("%s wins the game!" % self.display_name(self.winner))
        self.schedule_server_action()
        self.touch()
        return None

    def do_rematch(self, seat):
        """Host resets a finished game back to the lobby, keeping the
        human players. AI-filled and resigned seats become empty again
        (the host's own seat is restored if the host had resigned).
        Returns error string or None."""
        if seat != self.host_seat:
            return "Only the host can start a rematch"
        if self.winner == -1 or self.phase != PHASE_FINISHED:
            return "The game is not finished yet"
        for s in range(4):
            player = self.players[s]
            if s == self.host_seat and player["playerId"]:
                player["type"] = "human"
                player["resigned"] = False
            elif player["type"] == "human" and not player.get("resigned"):
                pass  # keep waiting human players
            else:
                self.players[s] = {"name": "", "type": "empty",
                                   "playerId": None, "resigned": False}
        self.started = False
        self.tokens = [[BASE] * 4 for _ in range(4)]
        self.turn = 0
        self.dice = 0
        self.phase = PHASE_LOBBY
        self.winner = -1
        self.consecutive_sixes = 0
        self.next_action_at = 0.0
        self.add_log("Rematch! Waiting in the lobby - host can start again.")
        self.touch()
        return None


ROOMS = {}
ROOMS_LOCK = threading.Lock()
ROOM_TTL_SECONDS = 6 * 60 * 60


def new_room_code():
    alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"  # no easily confused chars
    while True:
        code = "".join(random.choice(alphabet) for _ in range(6))
        if code not in ROOMS:
            return code


def get_room(code):
    with ROOMS_LOCK:
        return ROOMS.get((code or "").upper())


def background_loop():
    while True:
        time.sleep(0.2)
        now = time.time()
        with ROOMS_LOCK:
            rooms = list(ROOMS.values())
            stale = [c for c, r in ROOMS.items()
                     if now - r.updated_at > ROOM_TTL_SECONDS]
            for code in stale:
                del ROOMS[code]
        for room in rooms:
            if room.next_action_at and now >= room.next_action_at:
                with room.lock:
                    # Re-check inside the lock; a human action may have
                    # rescheduled meanwhile.
                    if room.next_action_at and time.time() >= room.next_action_at:
                        room.next_action_at = 0.0
                        room.server_step()


# ---------------------------------------------------------------- HTTP

class Handler(BaseHTTPRequestHandler):
    server_version = "SyberLudo/2.0"

    def log_message(self, fmt, *args):
        pass  # keep logs quiet; uncomment next line for debugging
        # sys.stderr.write("%s - %s\n" % (self.address_string(), fmt % args))

    def send_json(self, status, payload):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.end_headers()
        self.wfile.write(body)

    def read_json(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return {}
        raw = self.rfile.read(length)
        try:
            data = json.loads(raw.decode("utf-8"))
            return data if isinstance(data, dict) else {}
        except (ValueError, UnicodeDecodeError):
            return {}

    def do_OPTIONS(self):
        self.send_json(200, {"ok": True})

    def send_file(self, rel_path):
        web_root = os.path.realpath(
            os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "web")
        )
        rel_clean = rel_path.lstrip("/") or "index.html"
        target = os.path.realpath(os.path.join(web_root, rel_clean))
        if not (target == web_root or target.startswith(web_root + os.sep)) or not os.path.isfile(target):
            self.send_json(404, {"error": "Not found"})
            return
        ext = os.path.splitext(target)[1].lower()
        ctype = {
            ".html": "text/html; charset=utf-8",
            ".css": "text/css; charset=utf-8",
            ".js": "application/javascript; charset=utf-8",
            ".json": "application/json; charset=utf-8",
            ".png": "image/png",
            ".svg": "image/svg+xml",
        }.get(ext, "application/octet-stream")
        with open(target, "rb") as fh:
            body = fh.read()
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-cache")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        parsed = urlparse(self.path)
        parts = [p for p in parsed.path.split("/") if p]
        if parts == ["favicon.ico"]:
            self.send_response(204)
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        if parts == ["health"]:
            self.send_json(200, {"ok": True, "service": "SYBER Ludo server",
                                 "rooms": len(ROOMS)})
            return
        if not parts:
            accept = self.headers.get("Accept", "")
            if "text/html" in accept:
                self.send_file("index.html")
            else:
                self.send_json(200, {"ok": True, "service": "SYBER Ludo server",
                                     "rooms": len(ROOMS)})
            return
        if parts[0] in ("play", "web"):
            sub = "/".join(parts[1:]) or "index.html"
            self.send_file(sub)
            return
        if parts[0] in ("css", "js", "vendor", "index.html"):
            self.send_file("/".join(parts))
            return
        if len(parts) == 2 and parts[0] == "rooms":
            room = get_room(parts[1])
            if room is None:
                self.send_json(404, {"error": "Room not found"})
                return
            query = parse_qs(parsed.query)
            player_id = (query.get("playerId") or [None])[0]
            with room.lock:
                self.send_json(200, room.state(player_id))
            return
        self.send_json(404, {"error": "Not found"})

    def do_POST(self):
        parsed = urlparse(self.path)
        parts = [p for p in parsed.path.split("/") if p]
        data = self.read_json()

        if parts == ["rooms"]:
            name = str(data.get("name") or "Player").strip()[:20] or "Player"
            private = bool(data.get("private"))
            with ROOMS_LOCK:
                code = new_room_code()
                room = Room(code, private=private)
                ROOMS[code] = room
            player_id = uuid.uuid4().hex
            with room.lock:
                room.players[0] = {"name": name, "type": "human",
                                   "playerId": player_id, "resigned": False}
                room.host_seat = 0
                room.add_log("%s created the room." % name)
                room.touch()
                self.send_json(200, {"code": code, "playerId": player_id,
                                     "seat": 0, "state": room.state(player_id)})
            return

        if parts == ["rooms", "quick"]:
            self.handle_quick_join(data)
            return

        if len(parts) == 3 and parts[0] == "rooms":
            room = get_room(parts[1])
            if room is None:
                self.send_json(404, {"error": "Room not found"})
                return
            action = parts[2]
            with room.lock:
                if action == "join":
                    self.handle_join(room, data)
                elif action == "start":
                    self.handle_start(room, data)
                elif action == "roll":
                    self.handle_roll(room, data)
                elif action == "move":
                    self.handle_move(room, data)
                elif action == "chat":
                    self.handle_chat(room, data)
                elif action == "rematch":
                    self.handle_rematch(room, data)
                elif action == "resign":
                    self.handle_resign(room, data)
                else:
                    self.send_json(404, {"error": "Unknown action"})
            return

        self.send_json(404, {"error": "Not found"})

    # -- actions (room.lock held) -------------------------------------
    def handle_join(self, room, data):
        if room.started:
            self.send_json(400, {"error": "Game already started"})
            return
        name = str(data.get("name") or "Player").strip()[:20] or "Player"
        for seat in range(4):
            if room.players[seat]["type"] == "empty":
                player_id = uuid.uuid4().hex
                room.players[seat] = {"name": name, "type": "human",
                                      "playerId": player_id,
                                      "resigned": False}
                room.add_log("%s joined as %s." % (name, PLAYER_NAMES[seat]))
                room.touch()
                self.send_json(200, {"code": room.code, "playerId": player_id,
                                     "seat": seat,
                                     "state": room.state(player_id)})
                return
        self.send_json(400, {"error": "Room is full"})

    def require_seat(self, room, data):
        seat = room.seat_of(data.get("playerId"))
        if seat < 0:
            self.send_json(403, {"error": "You are not in this room"})
        return seat

    def handle_start(self, room, data):
        seat = self.require_seat(room, data)
        if seat < 0:
            return
        if room.started:
            self.send_json(400, {"error": "Game already started"})
            return
        if seat != room.host_seat:
            self.send_json(403, {"error": "Only the host can start the game"})
            return
        room.start_game()
        self.send_json(200, {"ok": True, "state": room.state(data.get("playerId"))})

    def handle_roll(self, room, data):
        seat = self.require_seat(room, data)
        if seat < 0:
            return
        if room.players[seat]["type"] != "human":
            self.send_json(403, {"error": "You resigned from this game"})
            return
        if seat != room.turn:
            self.send_json(400, {"error": "It is not your turn"})
            return
        error = room.do_roll()
        if error:
            self.send_json(400, {"error": error})
            return
        self.send_json(200, {"ok": True, "dice": room.dice,
                             "state": room.state(data.get("playerId"))})

    def handle_move(self, room, data):
        seat = self.require_seat(room, data)
        if seat < 0:
            return
        if room.players[seat]["type"] != "human":
            self.send_json(403, {"error": "You resigned from this game"})
            return
        if seat != room.turn:
            self.send_json(400, {"error": "It is not your turn"})
            return
        error = room.do_move(data.get("token"))
        if error:
            self.send_json(400, {"error": error})
            return
        self.send_json(200, {"ok": True,
                             "state": room.state(data.get("playerId"))})

    def handle_chat(self, room, data):
        seat = self.require_seat(room, data)
        if seat < 0:
            return
        error = room.add_chat(seat, data.get("text"))
        if error:
            self.send_json(400, {"error": error})
            return
        self.send_json(200, {"ok": True,
                             "state": room.state(data.get("playerId"))})

    def handle_rematch(self, room, data):
        seat = self.require_seat(room, data)
        if seat < 0:
            return
        error = room.do_rematch(seat)
        if error:
            status = 403 if "host" in error else 400
            self.send_json(status, {"error": error})
            return
        self.send_json(200, {"ok": True,
                             "state": room.state(data.get("playerId"))})

    def handle_resign(self, room, data):
        seat = self.require_seat(room, data)
        if seat < 0:
            return
        error = room.do_resign(seat)
        if error:
            self.send_json(400, {"error": error})
            return
        self.send_json(200, {"ok": True,
                             "state": room.state(data.get("playerId"))})

    def handle_quick_join(self, data):
        """Join any waiting public room with a free seat, else create one."""
        name = str(data.get("name") or "Player").strip()[:20] or "Player"
        player_id = uuid.uuid4().hex
        with ROOMS_LOCK:
            candidates = sorted(
                (r for r in ROOMS.values() if not r.private),
                key=lambda r: r.created_at)
            for room in candidates:
                with room.lock:
                    if room.started:
                        continue
                    free = [s for s in range(4)
                            if room.players[s]["type"] == "empty"]
                    if not free:
                        continue
                    seat = free[0]
                    room.players[seat] = {"name": name, "type": "human",
                                          "playerId": player_id,
                                          "resigned": False}
                    room.add_log("%s joined as %s." %
                                 (name, PLAYER_NAMES[seat]))
                    room.touch()
                    self.send_json(200, {
                        "code": room.code, "playerId": player_id,
                        "seat": seat, "quickJoined": True,
                        "state": room.state(player_id)})
                    return
            code = new_room_code()
            room = Room(code, private=False)
            ROOMS[code] = room
            with room.lock:
                room.players[0] = {"name": name, "type": "human",
                                   "playerId": player_id, "resigned": False}
                room.host_seat = 0
                room.add_log("%s created the room." % name)
                room.touch()
                self.send_json(200, {
                    "code": code, "playerId": player_id, "seat": 0,
                    "quickJoined": False, "state": room.state(player_id)})


def main():
    port = int(os.environ.get("PORT", "8765"))
    thread = threading.Thread(target=background_loop, daemon=True)
    thread.start()
    server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
    print("SYBER Ludo server listening on port %d" % port, flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
