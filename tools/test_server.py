#!/usr/bin/env python3
"""Rules tests + end-to-end HTTP flow test for the SYBER Ludo server.

Run:  python3 tools/test_server.py
Exits non-zero on the first failure.
"""

import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "server"))
import server  # noqa: E402

PASSED = []


def check(name, condition):
    if not condition:
        print("FAIL:", name)
        raise SystemExit(1)
    PASSED.append(name)
    print("ok  -", name)


def make_room():
    room = server.Room("TEST12")
    room.players[0] = {"name": "Host", "type": "human", "playerId": "host"}
    room.players[1] = {"name": "Guest", "type": "human", "playerId": "guest"}
    room.start_game()
    # Stop the background timing from interfering; tests drive manually.
    room.next_action_at = 0.0
    return room


def rules_tests():
    # Leave base only on a 6.
    tokens = [[-1] * 4 for _ in range(4)]
    check("no legal move from base without a 6",
          server.legal_moves(tokens, 0, 5) == [])
    check("all tokens can leave base on a 6",
          server.legal_moves(tokens, 0, 6) == [0, 1, 2, 3])

    # Exact roll to finish; overshoot blocked.
    tokens[0][0] = 55
    check("overshoot past 56 is blocked",
          not server.can_move(tokens, 0, 0, 2))
    check("exact roll to 56 allowed", server.can_move(tokens, 0, 0, 1))
    tokens[0][0] = 56
    check("finished token cannot move",
          not server.can_move(tokens, 0, 0, 6))

    # Capture on a normal cell + extra turn.
    room = make_room()
    room.tokens[0][0] = 8            # Red, absolute cell 8 is safe; use 10 below
    room.tokens[0][0] = 8
    room.tokens[1][0] = 49           # Green absolute (13+49)%52 = 10
    room.turn = 0
    room.phase = server.PHASE_ROLL
    room.do_roll(forced_value=2)     # Red 8 -> 10, captures Green
    check("capture roll enters move phase", room.phase == server.PHASE_MOVE)
    error = room.do_move(0)
    check("capture move accepted", error is None)
    check("captured token sent back to base", room.tokens[1][0] == -1)
    check("capture grants an extra turn",
          room.turn == 0 and room.phase == server.PHASE_ROLL)

    # Safe cell prevents capture (absolute 8).
    room = make_room()
    room.tokens[0][0] = 6            # Red -> 8 with a 2
    room.tokens[1][0] = 47           # Green absolute (13+47)%52 = 8 (safe)
    room.turn = 0
    room.phase = server.PHASE_ROLL
    room.do_roll(forced_value=2)
    room.do_move(0)
    check("safe cell prevents capture", room.tokens[1][0] == 47)
    check("no extra turn without capture/6/finish", room.turn == 1)

    # Rolling a 6 grants an extra turn; leaving base lands on progress 0.
    room = make_room()
    room.turn = 0
    room.phase = server.PHASE_ROLL
    room.do_roll(forced_value=6)
    room.do_move(2)
    check("token leaves base to progress 0", room.tokens[0][2] == 0)
    check("rolling 6 grants an extra turn", room.turn == 0)

    # Three consecutive sixes forfeits the turn.
    room = make_room()
    room.turn = 0
    room.consecutive_sixes = 2
    room.phase = server.PHASE_ROLL
    room.do_roll(forced_value=6)
    check("third six enters pass phase", room.phase == server.PHASE_PASS)
    room.do_pass()
    check("turn passes after three sixes", room.turn == 1)

    # No legal move -> pass phase.
    room = make_room()
    room.turn = 0
    room.phase = server.PHASE_ROLL
    room.do_roll(forced_value=3)     # all Red tokens still in base
    check("no legal move enters pass phase", room.phase == server.PHASE_PASS)

    # Finishing the last token wins.
    room = make_room()
    room.tokens[0] = [56, 56, 56, 55]
    room.turn = 0
    room.phase = server.PHASE_ROLL
    room.do_roll(forced_value=1)
    room.do_move(3)
    check("winner detected", room.winner == 0
          and room.phase == server.PHASE_FINISHED)

    # Illegal moves are rejected by the room logic.
    room = make_room()
    room.turn = 0
    room.phase = server.PHASE_ROLL
    check("move before rolling rejected", room.do_move(0) is not None)
    room.do_roll(forced_value=6)
    check("invalid token index rejected", room.do_move(9) is not None)
    check("state exposes movable tokens", room.state("host")["movable"]
          == [0, 1, 2, 3])


def v2_unit_tests():
    # Chat: sanitize, cap length, keep last 20, reject empty / non-member.
    room = make_room()
    check("chat accepted", room.add_chat(0, "Good luck!") is None)
    check("chat stored with seat and name",
          room.chat[-1]["seat"] == 0 and room.chat[-1]["name"] == "Host"
          and room.chat[-1]["text"] == "Good luck!")
    check("chat emoji accepted", room.add_chat(1, "\U0001F600") is None)
    check("empty chat rejected", room.add_chat(0, "   ") is not None)
    check("chat from non-member seat rejected",
          room.add_chat(9, "hi") is not None)
    room.add_chat(0, "x" * 200)
    check("chat text capped at 60 chars", len(room.chat[-1]["text"]) == 60)
    for i in range(25):
        room.add_chat(0, "msg %d" % i)
    check("chat history keeps last 20", len(room.chat) == 20)
    check("state exposes chat", len(room.state("host")["chat"]) == 20)

    # Resign in a running game: seat becomes AI, last human wins.
    room = make_room()  # Host + Guest humans, seats 2/3 AI
    check("resign accepted", room.do_resign(1) is None)
    check("resigned seat is AI-controlled",
          room.players[1]["type"] == "ai" and room.players[1]["resigned"])
    check("last remaining human wins on resign",
          room.winner == 0 and room.phase == server.PHASE_FINISHED)
    check("double resign rejected", room.do_resign(1) is not None)

    # Rematch: host only, finished games only, humans kept, AI seats freed.
    check("non-host rematch rejected", room.do_rematch(1) is not None)
    check("host rematch accepted", room.do_rematch(0) is None)
    state = room.state("host")
    check("rematch returns to lobby",
          not state["started"] and state["phase"] == "lobby"
          and state["winner"] == -1)
    check("rematch keeps host, frees resigned/AI seats",
          state["players"][0]["type"] == "human"
          and state["players"][1]["type"] == "empty"
          and state["players"][2]["type"] == "empty"
          and state["players"][3]["type"] == "empty")
    check("rematch resets tokens",
          all(v == -1 for row in state["tokens"] for v in row))
    check("rematch before finish rejected", room.do_rematch(0) is not None)

    # Resign in the lobby empties the seat and transfers host.
    room = server.Room("LOB123")
    room.players[0] = {"name": "Host", "type": "human", "playerId": "h",
                       "resigned": False}
    room.players[1] = {"name": "Guest", "type": "human", "playerId": "g",
                       "resigned": False}
    room.host_seat = 0
    check("lobby resign accepted", room.do_resign(0) is None)
    check("lobby resign empties seat and transfers host",
          room.players[0]["type"] == "empty" and room.host_seat == 1)

    # Sole human resigning against AI ends the game with an AI winner.
    room = server.Room("SOLO12")
    room.players[0] = {"name": "Host", "type": "human", "playerId": "h",
                       "resigned": False}
    room.start_game()
    room.next_action_at = 0.0
    room.tokens[2] = [56, 56, 40, 10]
    check("sole human resign accepted", room.do_resign(0) is None)
    check("leading AI declared winner", room.winner == 2
          and room.phase == server.PHASE_FINISHED)


# ------------------------------------------------------------------ HTTP

BASE_URL = "http://127.0.0.1:18765"


def http(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(
        BASE_URL + path, data=data, method=method,
        headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(request, timeout=5) as response:
            return response.status, json.loads(response.read().decode())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode())


def http_tests():
    env = dict(os.environ, PORT="18765")
    proc = subprocess.Popen(
        [sys.executable, os.path.join(ROOT, "server", "server.py")],
        env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    try:
        for _ in range(50):
            try:
                status, health = http("GET", "/")
                if status == 200:
                    break
            except Exception:
                time.sleep(0.1)
        else:
            raise SystemExit("server did not start")
        check("health endpoint", health.get("ok") is True)

        status, created = http("POST", "/rooms", {"name": "SYBER"})
        check("create room", status == 200 and len(created["code"]) == 6)
        code, host_id = created["code"], created["playerId"]

        status, joined = http("POST", "/rooms/%s/join" % code,
                              {"name": "Friend"})
        check("join room as seat 1", status == 200 and joined["seat"] == 1)
        guest_id = joined["playerId"]

        status, _ = http("POST", "/rooms/ZZZZZZ/join", {"name": "Nobody"})
        check("joining unknown room is 404", status == 404)

        status, _ = http("POST", "/rooms/%s/start" % code,
                         {"playerId": guest_id})
        check("non-host cannot start", status == 403)

        status, started = http("POST", "/rooms/%s/start" % code,
                               {"playerId": host_id})
        state = started["state"]
        check("host starts game", status == 200 and state["started"])
        check("empty seats became AI",
              state["players"][2]["type"] == "ai"
              and state["players"][3]["type"] == "ai")

        # Illegal actions.
        status, _ = http("POST", "/rooms/%s/move" % code,
                         {"playerId": host_id, "token": 0})
        check("move before roll rejected over HTTP", status == 400)
        status, _ = http("POST", "/rooms/%s/roll" % code,
                         {"playerId": guest_id})
        check("rolling out of turn rejected", status == 400)

        # Play: humans act when it is their turn, server AI plays itself.
        players = {0: host_id, 1: guest_id}
        actions = 0
        turns_seen = set()
        deadline = time.time() + 90
        last_version = -1
        while time.time() < deadline and actions < 14:
            status, state = http("GET", "/rooms/%s?playerId=%s"
                                 % (code, host_id))
            assert status == 200
            turns_seen.add(state["turn"])
            if state["version"] != last_version:
                last_version = state["version"]
                for row in state["tokens"]:
                    for value in row:
                        assert -1 <= value <= 56, state["tokens"]
            seat = state["turn"]
            if seat in players and state["phase"] == "roll":
                status, _ = http("POST", "/rooms/%s/roll" % code,
                                 {"playerId": players[seat]})
                assert status == 200
                actions += 1
            elif seat in players and state["phase"] == "move":
                token = state["movable"][0]
                status, _ = http("POST", "/rooms/%s/move" % code,
                                 {"playerId": players[seat], "token": token})
                assert status == 200
                actions += 1
            else:
                time.sleep(0.4)

        check("played %d human actions with AI seats moving" % actions,
              actions >= 10)
        check("turn rotated through multiple seats", len(turns_seen) >= 3)
        status, state = http("GET", "/rooms/%s?playerId=%s" % (code, host_id))
        check("state stayed consistent (version %d, log %d entries)"
              % (state["version"], len(state["log"])),
              state["version"] > 10 and len(state["log"]) > 0)
        moved = sum(1 for row in state["tokens"] for v in row if v != -1)
        check("tokens entered the board (%d out of base)" % moved, moved >= 1)

        # ---- v2: private rooms, quick join, chat, resign, rematch ----
        status, priv = http("POST", "/rooms",
                            {"name": "Priv", "private": True})
        check("create private room", status == 200
              and priv["state"]["private"] is True)
        priv_code = priv["code"]

        status, quick1 = http("POST", "/rooms/quick", {"name": "QuickA"})
        check("quick join does not enter private/started rooms",
              status == 200 and quick1["seat"] == 0
              and quick1["code"] != priv_code
              and quick1["state"]["private"] is False)
        q_code, q_host = quick1["code"], quick1["playerId"]

        status, quick2 = http("POST", "/rooms/quick", {"name": "QuickB"})
        check("second quick join lands in same public room",
              status == 200 and quick2["code"] == q_code
              and quick2["seat"] == 1 and quick2["quickJoined"] is True)
        q_guest = quick2["playerId"]

        # Chat over HTTP.
        status, chatted = http("POST", "/rooms/%s/chat" % q_code,
                               {"playerId": q_host, "text": "Good luck!"})
        check("chat message accepted", status == 200
              and chatted["state"]["chat"][-1]["text"] == "Good luck!"
              and chatted["state"]["chat"][-1]["seat"] == 0)
        status, _ = http("POST", "/rooms/%s/chat" % q_code,
                         {"playerId": "intruder", "text": "hi"})
        check("chat from non-member rejected", status == 403)
        status, _ = http("POST", "/rooms/%s/chat" % q_code,
                         {"playerId": q_guest, "text": "  "})
        check("empty chat rejected over HTTP", status == 400)
        status, chatted = http("POST", "/rooms/%s/chat" % q_code,
                               {"playerId": q_guest, "text": "y" * 120})
        check("long chat truncated to 60",
              status == 200
              and len(chatted["state"]["chat"][-1]["text"]) == 60)

        # Rematch before the game finishes is rejected.
        status, _ = http("POST", "/rooms/%s/start" % q_code,
                         {"playerId": q_host})
        check("quick room host starts", status == 200)
        status, _ = http("POST", "/rooms/%s/rematch" % q_code,
                         {"playerId": q_host})
        check("rematch before finish rejected over HTTP", status == 400)

        # Guest resigns -> host is last human and wins.
        status, resigned = http("POST", "/rooms/%s/resign" % q_code,
                                {"playerId": q_guest})
        rstate = resigned["state"]
        check("resign accepted over HTTP", status == 200
              and rstate["players"][1]["type"] == "ai"
              and rstate["players"][1]["resigned"] is True)
        check("last human wins after resign",
              rstate["winner"] == 0 and rstate["phase"] == "finished")

        # Resigned player can no longer roll.
        status, _ = http("POST", "/rooms/%s/roll" % q_code,
                         {"playerId": q_guest})
        check("resigned player cannot roll", status in (400, 403))

        # Rematch: non-host rejected, host resets to lobby, can restart.
        status, _ = http("POST", "/rooms/%s/rematch" % q_code,
                         {"playerId": q_guest})
        check("non-host rematch rejected over HTTP", status == 403)
        status, rematched = http("POST", "/rooms/%s/rematch" % q_code,
                                 {"playerId": q_host})
        mstate = rematched["state"]
        check("host rematch resets to lobby", status == 200
              and not mstate["started"] and mstate["winner"] == -1
              and mstate["players"][0]["type"] == "human"
              and mstate["players"][1]["type"] == "empty")
        status, restarted = http("POST", "/rooms/%s/start" % q_code,
                                 {"playerId": q_host})
        check("game restarts after rematch", status == 200
              and restarted["state"]["started"])
    finally:
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.kill()


if __name__ == "__main__":
    rules_tests()
    v2_unit_tests()
    http_tests()
    print("\nALL %d CHECKS PASSED" % len(PASSED))
