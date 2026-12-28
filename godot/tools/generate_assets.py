#!/usr/bin/env python3
"""Generate SYBER Ludo binary assets (icon.png + sound .wav files).

Binary assets are generated in CI instead of committed, so the repo
stays text-only. Run from anywhere: paths resolve relative to the
Godot project root (parent of this tools/ folder).
"""
import math
import os
import struct
import wave
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SR = 22050


def write_wav(path, samples):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    frames = b"".join(
        struct.pack("<h", max(-32767, min(32767, int(s * 32767))))
        for s in samples
    )
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(frames)


def tone(freq, dur, vol=0.5, slide=0.0, decay=3.0):
    n = int(SR * dur)
    out = []
    phase = 0.0
    for i in range(n):
        t = i / SR
        f = freq + slide * t
        phase += 2 * math.pi * f / SR
        env = math.exp(-decay * t)
        out.append(vol * env * math.sin(phase))
    return out


def mix(*tracks):
    n = max(len(t) for t in tracks)
    out = [0.0] * n
    for t in tracks:
        for i, s in enumerate(t):
            out[i] += s
    peak = max(0.001, max(abs(s) for s in out))
    if peak > 0.95:
        out = [s * 0.95 / peak for s in out]
    return out


def seq(notes, note_dur=0.14, vol=0.45):
    out = []
    for f in notes:
        out.extend(tone(f, note_dur, vol, decay=2.0))
    return out


def noise_burst(dur, vol=0.4):
    n = int(SR * dur)
    out = []
    state = 12345
    for i in range(n):
        state = (state * 1103515245 + 12345) & 0x7FFFFFFF
        env = math.exp(-6.0 * i / SR)
        out.append(vol * env * ((state / 0x40000000) - 1.0))
    return out


def make_sounds():
    d = os.path.join(ROOT, "assets", "sounds")
    write_wav(os.path.join(d, "click.wav"), tone(880, 0.07, 0.4, decay=18))
    write_wav(os.path.join(d, "dice.wav"),
              mix(noise_burst(0.25, 0.35), tone(220, 0.25, 0.25, slide=300)))
    write_wav(os.path.join(d, "hop.wav"), tone(520, 0.09, 0.4, slide=500, decay=10))
    write_wav(os.path.join(d, "capture.wav"),
              mix(tone(160, 0.35, 0.6, slide=-200, decay=5), noise_burst(0.2, 0.3)))
    write_wav(os.path.join(d, "chat.wav"), seq([990, 1320], 0.07, 0.35))
    write_wav(os.path.join(d, "turn.wav"), seq([660, 880], 0.09, 0.35))
    write_wav(os.path.join(d, "win.wav"),
              seq([523, 659, 784, 1047, 784, 1047], 0.16, 0.5))
    write_wav(os.path.join(d, "lose.wav"),
              seq([392, 330, 262, 196], 0.2, 0.45))
    # Soft menu music loop: gentle chord arpeggio, ~8 seconds.
    chords = [[262, 330, 392], [220, 262, 330], [175, 220, 262], [196, 247, 294]]
    music = []
    for chord in chords * 2:
        for f in chord:
            music.extend(tone(f, 0.34, 0.22, decay=1.2))
    write_wav(os.path.join(d, "music.wav"), music)


def make_icon():
    size = 512
    # RGB pixel buffer
    px = bytearray(size * size * 3)

    def set_px(x, y, rgb):
        if 0 <= x < size and 0 <= y < size:
            i = (y * size + x) * 3
            px[i:i + 3] = bytes(rgb)

    def rect(x0, y0, x1, y1, rgb):
        for y in range(y0, y1):
            for x in range(x0, x1):
                set_px(x, y, rgb)

    def circle(cx, cy, r, rgb):
        for y in range(cy - r, cy + r):
            for x in range(cx - r, cx + r):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                    set_px(x, y, rgb)

    # Background gradient (deep purple to blue)
    for y in range(size):
        t = y / size
        rgb = (int(58 + 20 * t), int(20 + 40 * t), int(110 + 60 * t))
        rect(0, y, size, y + 1, rgb)
    # Board
    rect(56, 56, 456, 456, (250, 248, 240))
    colors = [(229, 57, 53), (67, 160, 71), (253, 216, 53), (30, 136, 229)]
    quads = [(56, 56), (296, 56), (296, 296), (56, 296)]
    for (qx, qy), c in zip(quads, colors):
        rect(qx, qy, qx + 160, qy + 160, c)
        rect(qx + 28, qy + 28, qx + 132, qy + 132, (255, 255, 255))
        for dx in (52, 108):
            for dy in (52, 108):
                circle(qx + dx, qy + dy, 20, c)
                circle(qx + dx, qy + dy, 9, (255, 255, 255))
    # Center + dice
    circle(256, 256, 62, (255, 193, 7))
    circle(256, 256, 48, (255, 255, 255))
    for dx, dy in [(-24, -24), (24, -24), (0, 0), (-24, 24), (24, 24)]:
        circle(256 + dx, 256 + dy, 10, (33, 33, 33))

    raw = b""
    stride = size * 3
    for y in range(size):
        raw += b"\x00" + bytes(px[y * stride:(y + 1) * stride])

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        c += struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        return c

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9))
    png += chunk(b"IEND", b"")
    with open(os.path.join(ROOT, "icon.png"), "wb") as f:
        f.write(png)


if __name__ == "__main__":
    make_sounds()
    make_icon()
    print("Assets generated in", ROOT)
