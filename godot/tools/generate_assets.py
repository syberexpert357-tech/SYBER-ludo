#!/usr/bin/env python3
"""Generate SYBER Ludo binary assets (icon, sounds, 3D textures).

Binary assets are generated in CI instead of committed, so the repo
stays text-only. Run from anywhere: paths resolve relative to the
Godot project root (parent of this tools/ folder).
"""
import math
import os
import random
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
    # Supersampled royal icon: draw at 4x, box-downsample for AA edges.
    size = 512
    SS = 4
    W = size * SS
    px = bytearray(W * W * 3)

    def rect(x0, y0, x1, y1, rgb):
        x0, y0, x1, y1 = x0 * SS, y0 * SS, x1 * SS, y1 * SS
        row = bytes(rgb) * max(0, x1 - x0)
        for y in range(max(0, y0), min(W, y1)):
            i = (y * W + x0) * 3
            px[i:i + len(row)] = row

    def circle(cx, cy, r, rgb):
        cx, cy, r = cx * SS, cy * SS, r * SS
        for y in range(max(0, cy - r), min(W, cy + r)):
            dy = y - cy
            dx = int((r * r - dy * dy) ** 0.5)
            x0 = max(0, cx - dx)
            x1 = min(W, cx + dx)
            i = (y * W + x0) * 3
            px[i:i + (x1 - x0) * 3] = bytes(rgb) * (x1 - x0)

    # Background gradient (deep purple to blue)
    for y in range(size):
        t = y / size
        rgb = (int(30 - 21 * t), int(75 - 51 * t), int(158 - 100 * t))  # sapphire -> midnight
        rect(0, y, size, y + 1, rgb)
    # Gold frame + board
    rect(40, 40, 472, 472, (92, 40, 18))
    rect(48, 48, 464, 464, (242, 189, 66))
    rect(56, 56, 456, 456, (250, 246, 238))
    colors = [(229, 57, 53), (67, 160, 71), (253, 216, 53), (30, 136, 229)]
    quads = [(56, 56), (296, 56), (296, 296), (56, 296)]
    for (qx, qy), c in zip(quads, colors):
        rect(qx, qy, qx + 160, qy + 160, c)
        rect(qx + 28, qy + 28, qx + 132, qy + 132, (255, 255, 255))
        for dx in (52, 108):
            for dy in (52, 108):
                circle(qx + dx, qy + dy, 20, c)
                circle(qx + dx, qy + dy, 9, (255, 255, 255))
    # Crown emblem
    for cx0, cy0 in [(196, 108), (256, 84), (316, 108)]:
        circle(cx0, cy0, 17, (242, 189, 66))
    rect(188, 104, 324, 140, (242, 189, 66))
    circle(256, 122, 12, (220, 38, 60))
    # Center + dice
    circle(256, 256, 62, (242, 189, 66))
    circle(256, 256, 48, (255, 255, 255))
    for dx, dy in [(-24, -24), (24, -24), (0, 0), (-24, 24), (24, 24)]:
        circle(256 + dx, 256 + dy, 10, (33, 33, 33))

    # Box downsample SSxSS -> anti-aliased 512px icon.
    out = bytearray(size * size * 3)
    n = SS * SS
    for y in range(size):
        for x in range(size):
            r = g = b = 0
            for dy in range(SS):
                base = ((y * SS + dy) * W + x * SS) * 3
                for dx in range(SS):
                    i = base + dx * 3
                    r += px[i]; g += px[i + 1]; b += px[i + 2]
            o = (y * size + x) * 3
            out[o] = r // n; out[o + 1] = g // n; out[o + 2] = b // n
    px = out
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


# ---------------------------------------------------------- 3D textures
# Procedural PBR albedo maps for the realistic 3D board. Pure stdlib:
# value-noise fbm + domain-specific shaping (wood grain, marble veins,
# felt fibres, brushed gold, leather).

def _noise_grid(rng, cells):
    return [[rng.random() for _ in range(cells + 1)] for _ in range(cells + 1)]


def _sample(grid, u, v):
    cells = len(grid) - 1
    x = u * cells
    y = v * cells
    xi = min(int(x), cells - 1)
    yi = min(int(y), cells - 1)
    xf = x - xi
    yf = y - yi
    sx = xf * xf * (3 - 2 * xf)
    sy = yf * yf * (3 - 2 * yf)
    a = grid[yi][xi] * (1 - sx) + grid[yi][xi + 1] * sx
    b = grid[yi + 1][xi] * (1 - sx) + grid[yi + 1][xi + 1] * sx
    return a * (1 - sy) + b * sy


def _fbm(grids, u, v):
    total = 0.0
    amp = 0.55
    for g in grids:
        total += amp * _sample(g, u, v)
        amp *= 0.55
    return total


def _write_png(path, size, pixel_fn):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        v = y / size
        for x in range(size):
            r, g, b = pixel_fn(x / size, v)
            raw += bytes((max(0, min(255, int(r))),
                          max(0, min(255, int(g))),
                          max(0, min(255, int(b)))))

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 6))
    png += chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def _lerp3(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def make_textures():
    d = os.path.join(ROOT, "assets", "textures")
    size = 512

    # Dark walnut wood: long grain streaks warped by noise.
    rng = random.Random(7101)
    grids = [_noise_grid(rng, c) for c in (4, 8, 16, 32)]
    fine = _noise_grid(rng, 64)

    def wood(u, v):
        warp = _fbm(grids, u, v) * 0.35
        grain = 0.5 + 0.5 * math.sin((v * 26 + warp * 6) * math.pi)
        grain = grain ** 1.6
        streak = _sample(fine, u, (v * 8) % 1.0) * 0.25
        t = max(0.0, min(1.0, grain * 0.75 + streak))
        return _lerp3((52, 30, 16), (146, 96, 54), t)

    _write_png(os.path.join(d, "wood.png"), size, wood)

    # Ivory marble: soft clouds + thin grey-gold veins.
    rng = random.Random(7202)
    grids = [_noise_grid(rng, c) for c in (3, 6, 12, 24)]

    def marble(u, v):
        n = _fbm(grids, u, v)
        vein = abs(math.sin((u * 3.1 + v * 1.7 + n * 4.2) * math.pi))
        vein = max(0.0, 1.0 - vein * 6.0) ** 2
        base = _lerp3((226, 220, 205), (248, 245, 238), n)
        return _lerp3(base, (150, 142, 128), vein * 0.75)

    _write_png(os.path.join(d, "marble.png"), size, marble)

    # Black marble: near-black stone, bright veins.
    rng = random.Random(7303)
    grids = [_noise_grid(rng, c) for c in (3, 6, 12, 24)]

    def black_marble(u, v):
        n = _fbm(grids, u, v)
        vein = abs(math.sin((u * 2.6 - v * 2.2 + n * 4.6) * math.pi))
        vein = max(0.0, 1.0 - vein * 7.0) ** 2
        base = _lerp3((16, 16, 22), (42, 42, 54), n)
        return _lerp3(base, (212, 196, 160), vein * 0.85)

    _write_png(os.path.join(d, "marble_black.png"), size, black_marble)

    # Emerald felt: fine fibre noise.
    rng = random.Random(7404)
    grids = [_noise_grid(rng, c) for c in (8, 32, 96)]

    def felt(u, v):
        n = _fbm(grids, u, v)
        fibre = _sample(grids[2], (u * 6) % 1.0, v)
        t = max(0.0, min(1.0, n * 0.8 + fibre * 0.35))
        return _lerp3((8, 62, 42), (24, 116, 78), t)

    _write_png(os.path.join(d, "felt.png"), size, felt)

    # Brushed gold: horizontal brushing over warm metal.
    rng = random.Random(7505)
    grids = [_noise_grid(rng, c) for c in (4, 16)]
    brush = _noise_grid(rng, 128)

    def gold(u, v):
        n = _fbm(grids, u, v)
        lines = _sample(brush, u, (v * 24) % 1.0)
        t = max(0.0, min(1.0, 0.35 + n * 0.45 + lines * 0.35))
        return _lerp3((140, 98, 28), (246, 205, 105), t)

    _write_png(os.path.join(d, "gold.png"), size, gold)

    # Dark leather for dice tray / accents.
    rng = random.Random(7606)
    grids = [_noise_grid(rng, c) for c in (16, 48, 96)]

    def leather(u, v):
        n = _fbm(grids, u, v)
        t = max(0.0, min(1.0, n * 1.15))
        return _lerp3((38, 24, 18), (92, 62, 44), t)

    _write_png(os.path.join(d, "leather.png"), size, leather)


if __name__ == "__main__":
    make_sounds()
    make_icon()
    make_textures()
    print("Assets generated in", ROOT)
