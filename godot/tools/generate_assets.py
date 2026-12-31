#!/usr/bin/env python3
"""Generate SYBER Ludo binary assets (icon, sounds, PBR textures, 3D dice faces, UI icons).

Pure Python stdlib (no Pillow/numpy required) so CI stays self-contained and the
git repository stays text-only. Run from anywhere; outputs live under godot/.
"""
import math
import os
import random
import struct
import wave
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SR = 22050


# --------------------------------------------------------------------- audio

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
    chords = [[262, 330, 392], [220, 262, 330], [175, 220, 262], [196, 247, 294]]
    music = []
    for chord in chords * 2:
        for f in chord:
            music.extend(tone(f, 0.34, 0.22, decay=1.2))
    write_wav(os.path.join(d, "music.wav"), music)


# ----------------------------------------------------------------- PNG helper

def _write_png_rgb(path, w, h, buf):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    stride = w * 3
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        raw.extend(buf[y * stride:(y + 1) * stride])
    _emit_png(path, w, h, 2, bytes(raw))


def _write_png_rgba(path, w, h, buf):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    stride = w * 4
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        raw.extend(buf[y * stride:(y + 1) * stride])
    _emit_png(path, w, h, 6, bytes(raw))


def _emit_png(path, w, h, color_type, raw):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(
            ">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, color_type, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 6))
    png += chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def _clamp(v, lo=0.0, hi=1.0):
    return lo if v < lo else (hi if v > hi else v)


def _smoothstep(a, b, x):
    t = _clamp((x - a) / (b - a)) if b != a else (1.0 if x >= b else 0.0)
    return t * t * (3.0 - 2.0 * t)


def _lerp3(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)


# --------------------------------------------------------------- PBR textures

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


def _gen_rgb_tex(path, size, fn):
    buf = bytearray(size * size * 3)
    inv = 1.0 / size
    idx = 0
    for y in range(size):
        v = y * inv
        for x in range(size):
            r, g, b = fn(x * inv, v)
            buf[idx] = max(0, min(255, int(r)))
            buf[idx + 1] = max(0, min(255, int(g)))
            buf[idx + 2] = max(0, min(255, int(b)))
            idx += 3
    _write_png_rgb(path, size, size, buf)


def make_textures():
    d = os.path.join(ROOT, "assets", "textures")
    size = 256

    rng = random.Random(7101)
    grids = [_noise_grid(rng, c) for c in (4, 8, 16, 32)]
    fine = _noise_grid(rng, 64)

    def wood(u, v):
        warp = _fbm(grids, u, v) * 0.35
        grain = (0.5 + 0.5 * math.sin((v * 26 + warp * 6) * math.pi)) ** 1.6
        streak = _sample(fine, u, (v * 8) % 1.0) * 0.25
        t = _clamp(grain * 0.75 + streak)
        return _lerp3((68, 34, 16), (168, 102, 54), t)

    _gen_rgb_tex(os.path.join(d, "wood.png"), size, wood)

    rng = random.Random(7202)
    grids2 = [_noise_grid(rng, c) for c in (3, 6, 12, 24)]

    def marble(u, v):
        n = _fbm(grids2, u, v)
        vein = abs(math.sin((u * 3.1 + v * 1.7 + n * 4.2) * math.pi))
        vein = max(0.0, 1.0 - vein * 6.0) ** 2
        base = _lerp3((234, 228, 214), (252, 249, 242), n)
        return _lerp3(base, (176, 166, 148), vein * 0.65)

    _gen_rgb_tex(os.path.join(d, "marble.png"), size, marble)

    rng = random.Random(7303)
    grids3 = [_noise_grid(rng, c) for c in (3, 6, 12, 24)]

    def black_marble(u, v):
        n = _fbm(grids3, u, v)
        vein = abs(math.sin((u * 2.6 - v * 2.2 + n * 4.6) * math.pi))
        vein = max(0.0, 1.0 - vein * 7.0) ** 2
        base = _lerp3((20, 22, 30), (48, 50, 64), n)
        return _lerp3(base, (220, 198, 148), vein * 0.85)

    _gen_rgb_tex(os.path.join(d, "marble_black.png"), size, black_marble)

    rng = random.Random(7404)
    grids4 = [_noise_grid(rng, c) for c in (8, 32, 64)]

    def felt(u, v):
        n = _fbm(grids4, u, v)
        fibre = _sample(grids4[2], (u * 6) % 1.0, v)
        t = _clamp(n * 0.8 + fibre * 0.35)
        return _lerp3((10, 68, 46), (26, 122, 82), t)

    _gen_rgb_tex(os.path.join(d, "felt.png"), size, felt)

    rng = random.Random(7505)
    grids5 = [_noise_grid(rng, c) for c in (4, 16)]
    brush = _noise_grid(rng, 96)

    def gold(u, v):
        n = _fbm(grids5, u, v)
        lines = _sample(brush, u, (v * 20) % 1.0)
        t = _clamp(0.35 + n * 0.45 + lines * 0.35)
        return _lerp3((168, 118, 32), (252, 218, 118), t)

    _gen_rgb_tex(os.path.join(d, "gold.png"), size, gold)

    rng = random.Random(7606)
    grids6 = [_noise_grid(rng, c) for c in (16, 48, 64)]

    def leather(u, v):
        n = _fbm(grids6, u, v)
        t = _clamp(n * 1.15)
        return _lerp3((34, 22, 16), (88, 56, 40), t)

    _gen_rgb_tex(os.path.join(d, "leather.png"), size, leather)


# ----------------------------------------------------------- 3D dice textures

PIPS = {
    1: [(0.5, 0.5)],
    2: [(0.28, 0.28), (0.72, 0.72)],
    3: [(0.25, 0.25), (0.5, 0.5), (0.75, 0.75)],
    4: [(0.28, 0.28), (0.72, 0.28), (0.28, 0.72), (0.72, 0.72)],
    5: [(0.25, 0.25), (0.75, 0.25), (0.5, 0.5), (0.25, 0.75), (0.75, 0.75)],
    6: [(0.28, 0.22), (0.72, 0.22), (0.28, 0.5), (0.72, 0.5), (0.28, 0.78), (0.72, 0.78)],
}


def make_dice_faces():
    d = os.path.join(ROOT, "assets", "textures")
    size = 128
    styles = {
        "ivory": {
            "face": (250, 246, 236),
            "edge": (205, 198, 182),
            "border": (175, 165, 148),
            "pip": (32, 34, 52),
            "pip1": (222, 36, 52),
        },
        "obsidian": {
            "face": (28, 30, 38),
            "edge": (12, 13, 18),
            "border": (230, 184, 72),
            "pip": (244, 200, 84),
            "pip1": (244, 200, 84),
        },
        "neon": {
            "face": (14, 24, 56),
            "edge": (6, 10, 28),
            "border": (38, 224, 246),
            "pip": (58, 240, 255),
            "pip1": (255, 68, 138),
        },
    }
    for sname, st in styles.items():
        for val in range(1, 7):
            pr = 0.135 if val == 1 else 0.095
            pcol = st["pip1"] if val == 1 else st["pip"]
            pts = PIPS[val]

            def px(u, v):
                dx = abs(u - 0.5)
                dy = abs(v - 0.5)
                edge_d = max(dx, dy)
                # Subtle domed cushion shading + metallic/beveled edge rim.
                dome = 1.0 - 0.22 * ((u - 0.44) ** 2 + (v - 0.44) ** 2)
                c = _lerp3(st["edge"], st["face"], _clamp(dome))
                if edge_d > 0.44:
                    c = _lerp3(c, st["border"], _smoothstep(0.44, 0.48, edge_d))
                # Top-left soft highlight.
                spec = math.exp(-((u - 0.30) ** 2 + (v - 0.26) ** 2) * 8.0) * 0.18
                c = _lerp3(c, (255, 255, 255), spec)
                for pu, pv in pts:
                    dist = math.hypot(u - pu, v - pv)
                    if dist < pr + 0.03:
                        # Soft recessed outer ring shadow.
                        if dist > pr - 0.01:
                            ring = _smoothstep(pr + 0.03, pr, dist)
                            c = _lerp3(c, (0, 0, 0), ring * 0.22)
                        if dist < pr + 0.008:
                            cov = 1.0 - _smoothstep(pr - 0.008, pr + 0.008, dist)
                            # Spherical recessed pip shading + highlight dot.
                            nx = (u - pu) / max(pr, 1e-4)
                            ny = (v - pv) / max(pr, 1e-4)
                            lit = 0.72 + 0.28 * (-nx * 0.45 - ny * 0.55)
                            pc = (pcol[0] * lit, pcol[1] * lit, pcol[2] * lit)
                            hl = math.exp(-((nx + 0.35) ** 2 + (ny + 0.35) ** 2) * 3.5)
                            pc = _lerp3(pc, (255, 255, 255), hl * 0.55)
                            c = _lerp3(c, pc, cov)
                return c

            _gen_rgb_tex(os.path.join(d, f"dice_{sname}_{val}.png"), size, px)


# ------------------------------------------------------- analytic AA UI icons

class Canvas:
    def __init__(self, size):
        self.w = size
        self.h = size
        self.buf = bytearray(size * size * 4)

    def blend_px(self, x, y, r, g, b, a):
        if a <= 0.0 or x < 0 or y < 0 or x >= self.w or y >= self.h:
            return
        a = _clamp(a)
        i = (y * self.w + x) * 4
        da = self.buf[i + 3] / 255.0
        oa = a + da * (1.0 - a)
        if oa <= 1e-5:
            return
        self.buf[i] = int(_clamp((r * a + self.buf[i] * da * (1.0 - a)) / oa, 0, 255))
        self.buf[i + 1] = int(_clamp((g * a + self.buf[i + 1] * da * (1.0 - a)) / oa, 0, 255))
        self.buf[i + 2] = int(_clamp((b * a + self.buf[i + 2] * da * (1.0 - a)) / oa, 0, 255))
        self.buf[i + 3] = int(_clamp(oa * 255.0, 0, 255))

    def paint(self, fn):
        inv = 1.0 / self.w
        for y in range(self.h):
            v = (y + 0.5) * inv
            for x in range(self.w):
                res = fn((x + 0.5) * inv, v)
                if res is not None:
                    r, g, b, a = res
                    if a > 0.002:
                        self.blend_px(x, y, r, g, b, a)

    def save(self, path):
        _write_png_rgba(path, self.w, self.h, self.buf)


def _sd_rbox(px, py, cx, cy, hw, hh, rad):
    dx = abs(px - cx) - hw + rad
    dy = abs(py - cy) - hh + rad
    return math.hypot(max(dx, 0.0), max(dy, 0.0)) + min(max(dx, dy), 0.0) - rad


def _sd_seg(px, py, ax, ay, bx, by):
    vx, vy = bx - ax, by - ay
    wx, wy = px - ax, py - ay
    t = _clamp((wx * vx + wy * vy) / max(vx * vx + vy * vy, 1e-7))
    return math.hypot(wx - vx * t, wy - vy * t)


def _aa(sd, px_scale=96.0):
    return _clamp(0.5 - sd * px_scale)


def _point_in_poly(px, py, pts):
    inside = False
    j = len(pts) - 1
    for i in range(len(pts)):
        xi, yi = pts[i]
        xj, yj = pts[j]
        if ((yi > py) != (yj > py)) and (px < (xj - xi) * (py - yi) / ((yj - yi) or 1e-9) + xi):
            inside = not inside
        j = i
    # Distance to edges for smooth AA.
    min_d = 1e9
    for i in range(len(pts)):
        ax, ay = pts[i]
        bx, by = pts[(i + 1) % len(pts)]
        min_d = min(min_d, _sd_seg(px, py, ax, ay, bx, by))
    return -min_d if inside else min_d


def _draw_crown_px(u, v, cx=0.5, cy=0.54, sc=1.0):
    x = (u - cx) / sc + 0.5
    y = (v - cy) / sc + 0.54
    poly = [(0.16, 0.64), (0.10, 0.30), (0.33, 0.48), (0.50, 0.22),
            (0.67, 0.48), (0.90, 0.30), (0.84, 0.64)]
    d_crown = _point_in_poly(x, y, poly)
    d_band = _sd_rbox(x, y, 0.50, 0.72, 0.34, 0.08, 0.04)
    d_tips = min(
        math.hypot(x - 0.10, y - 0.28) - 0.055,
        math.hypot(x - 0.50, y - 0.19) - 0.065,
        math.hypot(x - 0.90, y - 0.28) - 0.055,
    )
    d_all = min(d_crown, d_band, d_tips)
    a = _aa(d_all, 85.0 * sc)
    if a <= 0.002:
        return None
    # 3D metallic gold shading.
    grad = _clamp(1.0 - (y - 0.2) * 1.1)
    rim = _smoothstep(-0.025, 0.0, d_all)
    col = _lerp3((180, 110, 16), (255, 224, 102), grad)
    col = _lerp3(col, (110, 62, 8), rim * 0.65)
    # Highlight on left facets.
    spec = math.exp(-((x - 0.40) ** 2 + (y - 0.40) ** 2) * 12.0) * 0.45
    col = _lerp3(col, (255, 255, 255), spec)
    # Ruby center gem.
    d_gem = math.hypot(x - 0.50, y - 0.55) - 0.075
    if d_gem < 0.015:
        ga = _aa(d_gem, 85.0 * sc)
        gcol = _lerp3((210, 20, 48), (255, 130, 160), math.exp(-((x - 0.48) ** 2 + (y - 0.52) ** 2) * 120.0))
        col = _lerp3(col, gcol, ga)
    return (col[0], col[1], col[2], a)


def make_ui_icons():
    d = os.path.join(ROOT, "assets", "ui")
    S = 96

    # 1. Gold Coin
    c = Canvas(S)
    def coin_fn(u, v):
        d_sh = math.hypot(u - 0.50, v - 0.54) - 0.40
        d_coin = math.hypot(u - 0.50, v - 0.49) - 0.40
        if d_coin < 0.02:
            a = _aa(d_coin, S)
            nx = (u - 0.50) / 0.40
            ny = (v - 0.49) / 0.40
            r = math.hypot(nx, ny)
            lit = _clamp(0.68 - 0.32 * nx - 0.42 * ny)
            col = _lerp3((148, 86, 10), (252, 202, 54), lit)
            if 0.72 < r < 0.87:
                col = _lerp3(col, (255, 236, 132), 0.55)
            elif r >= 0.88:
                col = _lerp3(col, (108, 60, 6), 0.75)
            # Embossed star in center with rim shadow.
            d_st = _sd_star(u - 0.50, v - 0.49, 0.21, 0.092)
            if d_st < 0.02:
                col = _lerp3(col, (152, 92, 12), _aa(d_st, S) * 0.65)
            spec = math.exp(-((nx + 0.38) ** 2 + (ny + 0.42) ** 2) * 5.0)
            col = _lerp3(col, (255, 255, 255), spec * 0.65)
            return (col[0], col[1], col[2], a)
        if d_sh < 0.04:
            return (0, 0, 0, _aa(d_sh, S) * 0.38)
        return None
    c.paint(coin_fn)
    c.save(os.path.join(d, "coin.png"))

    # 2. Sapphire Diamond Gem
    c = Canvas(S)
    gem_poly = [(0.14, 0.38), (0.30, 0.18), (0.70, 0.18), (0.86, 0.38), (0.50, 0.86)]
    def gem_fn(u, v):
        dg = _point_in_poly(u, v, gem_poly)
        if dg > 0.02:
            return None
        a = _aa(dg, S)
        # Facets based on triangles.
        if v < 0.38:
            col = (145, 232, 255) if u < 0.50 else (76, 196, 252)
            if 0.30 < u < 0.70:
                col = _lerp3(col, (220, 248, 255), 0.35)
        else:
            col = (52, 166, 242) if u < 0.44 else ((28, 120, 224) if u > 0.56 else (96, 208, 255))
        edge = _smoothstep(-0.04, 0.0, dg)
        col = _lerp3(col, (220, 248, 255), edge * 0.55)
        spec = math.exp(-((u - 0.35) ** 2 + (v - 0.28) ** 2) * 45.0)
        col = _lerp3(col, (255, 255, 255), spec * 0.85)
        return (col[0], col[1], col[2], a)
    c.paint(gem_fn)
    c.save(os.path.join(d, "gem.png"))

    # 3. Royal Crown
    c = Canvas(S)
    c.paint(lambda u, v: _draw_crown_px(u, v, 0.5, 0.54, 1.0))
    c.save(os.path.join(d, "crown.png"))

    # 4. Cute 3D Robot (VS Computer)
    c = Canvas(S)
    def bot_fn(u, v):
        d_head = _sd_rbox(u, v, 0.50, 0.58, 0.33, 0.25, 0.14)
        d_ear = min(_sd_rbox(u, v, 0.13, 0.58, 0.05, 0.11, 0.03),
                    _sd_rbox(u, v, 0.87, 0.58, 0.05, 0.11, 0.03))
        d_stem = _sd_seg(u, v, 0.50, 0.33, 0.50, 0.17) - 0.03
        d_bulb = math.hypot(u - 0.50, v - 0.14) - 0.065
        d_all = min(d_head, d_ear, d_stem, d_bulb)
        if d_all > 0.03:
            return None
        a = _aa(d_all, S)
        if d_bulb < 0.015 and d_bulb <= d_stem:
            col = _lerp3((245, 50, 75), (255, 180, 195), math.exp(-((u - 0.48) ** 2 + (v - 0.12) ** 2) * 200.0))
            return (col[0], col[1], col[2], a)
        if d_ear < d_head and d_ear < 0.015:
            return (130, 155, 200, a)
        if d_stem < d_head and d_stem < 0.015:
            return (160, 180, 220, a)
        # White/silver robot head with 3D top sheen.
        lit = _clamp(1.0 - (v - 0.33) * 0.85)
        col = _lerp3((168, 185, 215), (248, 250, 255), lit)
        # Dark visor screen.
        d_vis = _sd_rbox(u, v, 0.50, 0.58, 0.24, 0.15, 0.08)
        if d_vis < 0.015:
            va = _aa(d_vis, S)
            vcol = (20, 32, 60)
            # Glowing cyan eyes + smile.
            de = min(math.hypot(u - 0.39, v - 0.55) - 0.052, math.hypot(u - 0.61, v - 0.55) - 0.052)
            if de < 0.02:
                vcol = _lerp3(vcol, (75, 242, 255), _aa(de, S))
            # Smile arc.
            sm = abs(math.hypot(u - 0.50, v - 0.56) - 0.11) - 0.018
            if v > 0.60 and sm < 0.015:
                vcol = _lerp3(vcol, (75, 242, 255), _aa(sm, S))
            col = _lerp3(col, vcol, va)
        return (col[0], col[1], col[2], a)
    c.paint(bot_fn)
    c.save(os.path.join(d, "bot.png"))

    # 5. Mini Ludo Board Icon (Pass N Play)
    c = Canvas(S)
    qcols = [(230, 57, 70), (31, 168, 85), (244, 180, 26), (34, 139, 230)]
    def board_fn(u, v):
        db = _sd_rbox(u, v, 0.50, 0.50, 0.41, 0.41, 0.09)
        if db > 0.02:
            return None
        a = _aa(db, S)
        col = (250, 246, 236)
        if db > -0.045:
            col = _lerp3((180, 125, 28), (245, 198, 72), _clamp(1.0 - v))
        else:
            # 4 quadrant yards.
            qx = 0 if u < 0.44 else (1 if u > 0.56 else -1)
            qy = 0 if v < 0.44 else (1 if v > 0.56 else -1)
            if qx != -1 and qy != -1:
                idx = (0 if qy == 0 and qx == 0 else (1 if qy == 0 and qx == 1 else (2 if qy == 1 and qx == 1 else 3)))
                col = qcols[idx]
                cx = 0.28 if qx == 0 else 0.72
                cy = 0.28 if qy == 0 else 0.72
                if math.hypot(u - cx, v - cy) < 0.095:
                    col = (255, 255, 255)
                if math.hypot(u - cx, v - cy) < 0.055:
                    col = _lerp3(qcols[idx], (0, 0, 0), 0.22)
            dc = math.hypot(u - 0.50, v - 0.50) - 0.085
            if dc < 0.015:
                col = _lerp3(col, (245, 192, 66), _aa(dc, S))
        return (col[0], col[1], col[2], a)
    c.paint(board_fn)
    c.save(os.path.join(d, "board.png"))

    # 6. Globe (Online)
    c = Canvas(S)
    def globe_fn(u, v):
        d = math.hypot(u - 0.50, v - 0.50) - 0.40
        if d > 0.02:
            return None
        a = _aa(d, S)
        nx = (u - 0.50) / 0.40
        ny = (v - 0.50) / 0.40
        nz = math.sqrt(max(0.0, 1.0 - nx * nx - ny * ny))
        lit = _clamp(0.45 + 0.55 * (-nx * 0.35 - ny * 0.4 + nz * 0.75))
        # Continents.
        land = math.sin(nx * 3.8 + ny * 1.4) + math.cos(ny * 4.5 - nx * 2.0)
        base = (48, 198, 108) if land > 0.42 else (28, 138, 232)
        col = (base[0] * lit, base[1] * lit, base[2] * lit)
        # Meridian/latitude lines.
        if abs(ny % 0.35) < 0.035 or abs(nx % 0.42) < 0.035:
            col = _lerp3(col, (210, 245, 255), 0.32)
        if d > -0.025:
            col = _lerp3(col, (195, 240, 255), 0.65)
        spec = math.exp(-((nx + 0.35) ** 2 + (ny + 0.35) ** 2) * 5.0)
        col = _lerp3(col, (255, 255, 255), spec * 0.55)
        return (col[0], col[1], col[2], a)
    c.paint(globe_fn)
    c.save(os.path.join(d, "globe.png"))

    # 7. Friends Shields
    c = Canvas(S)
    def friends_fn(u, v):
        best = None
        for side, col_fill in ((-0.16, (44, 148, 230)), (0.16, (34, 188, 98))):
            sh = [(0.5 + side - 0.19, 0.22), (0.5 + side + 0.19, 0.22),
                  (0.5 + side + 0.19, 0.54), (0.5 + side, 0.80), (0.5 + side - 0.19, 0.54)]
            ds = _point_in_poly(u, v, sh)
            if ds < 0.02:
                a = _aa(ds, S)
                c_in = _lerp3(col_fill, (245, 198, 72), _smoothstep(-0.04, 0.0, ds))
                dh = math.hypot(u - (0.5 + side), v - 0.40) - 0.075
                db = math.hypot(u - (0.5 + side), v - 0.60) - 0.11
                if dh < 0.015 or (db < 0.015 and v < 0.60):
                    c_in = _lerp3(c_in, (255, 224, 178), _aa(min(dh, db), S))
                best = (c_in[0], c_in[1], c_in[2], a)
        return best
    c.paint(friends_fn)
    c.save(os.path.join(d, "friends.png"))

    # 8. Lock
    c = Canvas(S)
    def lock_fn(u, v):
        arc = abs(math.hypot(u - 0.50, v - 0.40) - 0.19) - 0.055
        if v > 0.42:
            arc = 1.0
        body = _sd_rbox(u, v, 0.50, 0.62, 0.28, 0.22, 0.07)
        d = min(arc, body)
        if d > 0.02:
            return None
        a = _aa(d, S)
        col = _lerp3((185, 126, 20), (252, 212, 88), _clamp(1.0 - v))
        kh = min(math.hypot(u - 0.50, v - 0.58) - 0.06, _sd_seg(u, v, 0.50, 0.58, 0.50, 0.72) - 0.03)
        if kh < 0.015 and body < 0:
            col = _lerp3(col, (58, 40, 10), _aa(kh, S))
        return (col[0], col[1], col[2], a)
    c.paint(lock_fn)
    c.save(os.path.join(d, "lock.png"))

    # 9. Gift Chest
    c = Canvas(S)
    def gift_fn(u, v):
        box = _sd_rbox(u, v, 0.50, 0.62, 0.30, 0.22, 0.05)
        lid = _sd_rbox(u, v, 0.50, 0.38, 0.34, 0.09, 0.04)
        bow = min(abs(math.hypot(u - 0.39, v - 0.23) - 0.08) - 0.035,
                  abs(math.hypot(u - 0.61, v - 0.23) - 0.08) - 0.035)
        d = min(box, lid, bow)
        if d > 0.02:
            return None
        a = _aa(d, S)
        col = _lerp3((188, 28, 52), (242, 68, 92), _clamp(1.0 - v))
        if abs(u - 0.50) < 0.065 or bow < 0.01:
            col = _lerp3((198, 138, 24), (255, 224, 96), _clamp(1.0 - v))
        return (col[0], col[1], col[2], a)
    c.paint(gift_fn)
    c.save(os.path.join(d, "gift.png"))

    # 10. Spin Wheel
    c = Canvas(S)
    wcols = [(230, 57, 70), (244, 158, 18), (248, 218, 45), (42, 198, 108), (34, 198, 232), (148, 52, 230)]
    def wheel_fn(u, v):
        r = math.hypot(u - 0.50, v - 0.52)
        d = r - 0.40
        ptr = _point_in_poly(u, v, [(0.42, 0.04), (0.58, 0.04), (0.50, 0.20)])
        if ptr < 0.015:
            return (230, 38, 62, _aa(ptr, S))
        if d > 0.02:
            return None
        a = _aa(d, S)
        ang = (math.atan2(v - 0.52, u - 0.50) + math.pi) / (2 * math.pi)
        col = wcols[int(ang * 6.0) % 6]
        if r > 0.34:
            col = _lerp3((195, 136, 22), (255, 220, 95), _clamp(1.0 - v))
        elif r < 0.11:
            col = (255, 222, 105) if r > 0.05 else (255, 255, 255)
        return (col[0], col[1], col[2], a)
    c.paint(wheel_fn)
    c.save(os.path.join(d, "wheel.png"))

    # 11. Shop Cart
    c = Canvas(S)
    def shop_fn(u, v):
        segs = [
            _sd_seg(u, v, 0.14, 0.22, 0.25, 0.22),
            _sd_seg(u, v, 0.25, 0.22, 0.35, 0.64),
            _sd_seg(u, v, 0.35, 0.64, 0.78, 0.64),
            _sd_seg(u, v, 0.78, 0.64, 0.86, 0.32),
            _sd_seg(u, v, 0.28, 0.32, 0.86, 0.32),
        ]
        d = min(min(segs) - 0.045, math.hypot(u - 0.40, v - 0.78) - 0.075, math.hypot(u - 0.73, v - 0.78) - 0.075)
        if d > 0.02:
            return None
        col = _lerp3((225, 232, 248), (255, 255, 255), _clamp(1.0 - v))
        return (col[0], col[1], col[2], _aa(d, S))
    c.paint(shop_fn)
    c.save(os.path.join(d, "shop.png"))

    # 12. Themes Palette
    c = Canvas(S)
    def themes_fn(u, v):
        d = math.hypot(u - 0.50, v - 0.50) - 0.40
        if d > 0.02:
            return None
        col = _lerp3((210, 178, 128), (250, 232, 198), _clamp(1.0 - v))
        for ang, dc in zip((0.5, 2.0, 3.5, 5.0), qcols):
            bx, by = 0.50 + math.cos(ang) * 0.21, 0.50 + math.sin(ang) * 0.21
            db = math.hypot(u - bx, v - by) - 0.095
            if db < 0.015:
                col = _lerp3(col, dc, _aa(db, S))
        hole = math.hypot(u - 0.64, v - 0.64) - 0.08
        a = _aa(d, S) * (1.0 - _aa(hole, S))
        return (col[0], col[1], col[2], a)
    c.paint(themes_fn)
    c.save(os.path.join(d, "themes.png"))

    # 13. Home Castle (high-contrast cream+gold)
    c = Canvas(S)
    def home_fn(u, v):
        body = _sd_rbox(u, v, 0.50, 0.64, 0.30, 0.22, 0.04)
        t1 = _sd_rbox(u, v, 0.24, 0.42, 0.08, 0.16, 0.03)
        t2 = _sd_rbox(u, v, 0.76, 0.42, 0.08, 0.16, 0.03)
        tc = _sd_rbox(u, v, 0.50, 0.36, 0.11, 0.20, 0.03)
        roof = _point_in_poly(u, v, [(0.36, 0.22), (0.50, 0.08), (0.64, 0.22)])
        d = min(body, t1, t2, tc, roof)
        if d > 0.02:
            return None
        col = (255, 250, 236)
        if roof < 0.01:
            col = (225, 48, 68)
        door = _sd_rbox(u, v, 0.50, 0.74, 0.09, 0.12, 0.06)
        if door < 0.015:
            col = _lerp3(col, (58, 38, 18), _aa(door, S))
        return (col[0], col[1], col[2], _aa(d, S))
    c.paint(home_fn)
    c.save(os.path.join(d, "home.png"))

    # 14. Rules Scroll
    c = Canvas(S)
    def rules_fn(u, v):
        d = _sd_rbox(u, v, 0.50, 0.50, 0.28, 0.36, 0.07)
        if d > 0.02:
            return None
        col = (252, 245, 224)
        if d > -0.04:
            col = (240, 188, 64)
        for ly in (0.34, 0.48, 0.62, 0.74):
            if abs(v - ly) < 0.028 and 0.30 < u < 0.70:
                col = (95, 76, 48)
        return (col[0], col[1], col[2], _aa(d, S))
    c.paint(rules_fn)
    c.save(os.path.join(d, "rules.png"))

    # 15. Settings Gear
    c = Canvas(S)
    def gear_fn(u, v):
        dx, dy = u - 0.50, v - 0.50
        r = math.hypot(dx, dy)
        ang = math.atan2(dy, dx)
        teeth = 0.085 * max(0.0, math.cos(ang * 8.0))
        d = max(r - (0.33 + teeth), 0.15 - r)
        if d > 0.02:
            return None
        col = _lerp3((190, 134, 24), (255, 228, 118), _clamp(1.0 - v))
        return (col[0], col[1], col[2], _aa(d, S))
    c.paint(gear_fn)
    c.save(os.path.join(d, "settings.png"))

    # 16. Sound On / Off
    for on in (True, False):
        c = Canvas(S)
        def snd_fn(u, v):
            sp = _point_in_poly(u, v, [(0.16, 0.40), (0.34, 0.40), (0.54, 0.22),
                                       (0.54, 0.78), (0.34, 0.60), (0.16, 0.60)])
            d = sp
            if on:
                for rad in (0.18, 0.30):
                    w = abs(math.hypot(u - 0.54, v - 0.50) - rad) - 0.032
                    if u > 0.56:
                        d = min(d, w)
            if d < 0.02:
                col = _lerp3((205, 148, 32), (255, 224, 110), _clamp(1.0 - v))
                return (col[0], col[1], col[2], _aa(d, S))
            if not on:
                x1 = min(_sd_seg(u, v, 0.64, 0.34, 0.86, 0.66), _sd_seg(u, v, 0.86, 0.34, 0.64, 0.66)) - 0.04
                if x1 < 0.02:
                    return (238, 68, 82, _aa(x1, S))
            return None
        c.paint(snd_fn)
        c.save(os.path.join(d, "sound_on.png" if on else "sound_off.png"))

    # 17. Chat & Emoji
    c = Canvas(S)
    def chat_fn(u, v):
        bub = _sd_rbox(u, v, 0.50, 0.44, 0.36, 0.24, 0.14)
        tail = _point_in_poly(u, v, [(0.30, 0.62), (0.48, 0.62), (0.24, 0.82)])
        d = min(bub, tail)
        if d > 0.02:
            return None
        col = (255, 255, 255)
        for dx in (-0.17, 0.0, 0.17):
            if math.hypot(u - (0.50 + dx), v - 0.44) < 0.055:
                col = (56, 76, 132)
        return (col[0], col[1], col[2], _aa(d, S))
    c.paint(chat_fn)
    c.save(os.path.join(d, "chat.png"))

    c = Canvas(S)
    def emoji_fn(u, v):
        d = math.hypot(u - 0.50, v - 0.50) - 0.38
        if d > 0.02:
            return None
        col = _lerp3((235, 165, 18), (255, 232, 85), _clamp(1.0 - v))
        eyes = min(math.hypot(u - 0.37, v - 0.42) - 0.05, math.hypot(u - 0.63, v - 0.42) - 0.05)
        sm = abs(math.hypot(u - 0.50, v - 0.48) - 0.19) - 0.032
        if eyes < 0.015 or (v > 0.54 and sm < 0.015):
            col = _lerp3(col, (58, 40, 14), _aa(min(eyes, sm), S))
        return (col[0], col[1], col[2], _aa(d, S))
    c.paint(emoji_fn)
    c.save(os.path.join(d, "emoji.png"))

    # 18. Back / Pause / Close
    c = Canvas(S)
    c.paint(lambda u, v: (255, 255, 255, _aa(min(_sd_seg(u, v, 0.28, 0.50, 0.66, 0.24), _sd_seg(u, v, 0.28, 0.50, 0.66, 0.76)) - 0.075, S)))
    c.save(os.path.join(d, "back.png"))

    c = Canvas(S)
    c.paint(lambda u, v: (255, 255, 255, _aa(min(_sd_rbox(u, v, 0.36, 0.50, 0.075, 0.26, 0.03), _sd_rbox(u, v, 0.64, 0.50, 0.075, 0.26, 0.03)), S)))
    c.save(os.path.join(d, "pause.png"))

    c = Canvas(S)
    c.paint(lambda u, v: (255, 255, 255, _aa(min(_sd_seg(u, v, 0.28, 0.28, 0.72, 0.72), _sd_seg(u, v, 0.72, 0.28, 0.28, 0.72)) - 0.075, S)))
    c.save(os.path.join(d, "close.png"))

    # 19. Gold & Dim Stars for HUD progress
    for name, col in (("star_gold.png", (255, 212, 62)), ("star_dim.png", (120, 130, 160))):
        c = Canvas(48)
        c.paint(lambda u, v: (col[0], col[1], col[2], _aa(_sd_star(u - 0.5, v - 0.5, 0.42, 0.19), 48)))
        c.save(os.path.join(d, name))

    # 20. 4 Distinct Illustrated Player Avatars
    avatars = [
        ((212, 52, 68), (255, 208, 168), (58, 38, 28), True),     # Red Royal Hero
        ((28, 152, 86), (248, 200, 165), (92, 48, 26), False),    # Green Queen
        ((218, 154, 24), (245, 194, 156), (34, 30, 38), False),   # Yellow Princess
        ((38, 128, 216), (214, 158, 118), (30, 34, 48), True),    # Blue Knight
    ]
    for idx, (bg, skin, hair, has_crown) in enumerate(avatars):
        c = Canvas(S)
        def av_fn(u, v):
            d_ring = math.hypot(u - 0.50, v - 0.50) - 0.45
            if d_ring > 0.02:
                return None
            a = _aa(d_ring, S)
            col = _lerp3(bg, (bg[0] * 0.55, bg[1] * 0.55, bg[2] * 0.55), v)
            # Shoulders.
            d_body = math.hypot((u - 0.50) * 0.85, v - 0.90) - 0.30
            if d_body < 0.02:
                col = _lerp3(col, _lerp3(bg, (245, 198, 72), 0.35), _aa(d_body, S))
            # Hair back.
            d_hair = math.hypot(u - 0.50, v - 0.43) - 0.24
            if d_hair < 0.02:
                col = _lerp3(col, hair, _aa(d_hair, S))
            # Face.
            d_face = math.hypot(u - 0.50, v - 0.47) - 0.19
            if d_face < 0.02:
                fc = _lerp3(skin, (skin[0] * 0.82, skin[1] * 0.78, skin[2] * 0.75), _clamp((v - 0.30) * 1.4))
                col = _lerp3(col, fc, _aa(d_face, S))
                # Eyes & warm smile.
                de = min(math.hypot(u - 0.43, v - 0.46) - 0.026, math.hypot(u - 0.57, v - 0.46) - 0.026)
                sm = abs(math.hypot(u - 0.50, v - 0.48) - 0.085) - 0.015
                if de < 0.015:
                    col = _lerp3(col, (32, 26, 22), _aa(de, S))
                elif v > 0.52 and sm < 0.015:
                    col = _lerp3(col, (168, 74, 72), _aa(sm, S))
            # Hair fringe.
            if v < 0.37 and math.hypot(u - 0.50, v - 0.36) < 0.20:
                col = _lerp3(col, hair, 0.90)
            if has_crown:
                cr = _draw_crown_px(u, v, 0.50, 0.22, 0.42)
                if cr and cr[3] > 0.05:
                    col = _lerp3(col, cr[:3], cr[3])
            return (col[0], col[1], col[2], a)
        c.paint(av_fn)
        c.save(os.path.join(d, f"avatar_{idx}.png"))


def _sd_star(x, y, r_outer, r_inner):
    ang = math.atan2(y, x) + math.pi / 2.0
    r = math.hypot(x, y)
    sector = (2 * math.pi) / 5.0
    a = abs(((ang + sector * 0.5) % sector) - sector * 0.5)
    # Linear interpolation between outer and inner vertex.
    p0 = (r_outer, 0.0)
    p1 = (r_inner * math.cos(sector * 0.5), r_inner * math.sin(sector * 0.5))
    px, py = r * math.cos(a), r * math.sin(a)
    vx, vy = p1[0] - p0[0], p1[1] - p0[1]
    cross = (px - p0[0]) * vy - (py - p0[1]) * vx
    d = _sd_seg(px, py, p0[0], p0[1], p1[0], p1[1])
    return -d if cross > 0 else d


# ----------------------------------------------------------- launcher icon

def make_icon():
    size = 512
    c = Canvas(size)
    qcols = [(228, 48, 62), (32, 168, 86), (244, 182, 26), (34, 138, 232)]

    def icon_fn(u, v):
        # Royal sapphire gradient background.
        col = _lerp3((28, 72, 158), (10, 24, 62), _smoothstep(0.0, 1.0, math.hypot(u - 0.5, v - 0.4) * 1.15))
        # Outer mahogany & gold beveled frame.
        df = _sd_rbox(u, v, 0.50, 0.52, 0.43, 0.43, 0.09)
        if df < 0.01:
            col = _lerp3(col, (90, 38, 16), _aa(df, size))
        dg = _sd_rbox(u, v, 0.50, 0.52, 0.40, 0.40, 0.075)
        if dg < 0.01:
            gc = _lerp3((196, 136, 22), (255, 222, 102), _clamp(1.0 - v))
            col = _lerp3(col, gc, _aa(dg, size))
        db = _sd_rbox(u, v, 0.50, 0.52, 0.375, 0.375, 0.06)
        if db < 0.01:
            col = _lerp3(col, (250, 246, 236), _aa(db, size))
            # 4 Yards
            for qidx, (qx, qy) in enumerate(((0.30, 0.32), (0.70, 0.32), (0.70, 0.72), (0.30, 0.72))):
                dq = _sd_rbox(u, v, qx, qy, 0.16, 0.16, 0.04)
                if dq < 0.01:
                    col = _lerp3(col, qcols[qidx], _aa(dq, size))
                    di = _sd_rbox(u, v, qx, qy, 0.11, 0.11, 0.03)
                    if di < 0.01:
                        col = _lerp3(col, (255, 255, 255), _aa(di, size))
                    for dx in (-0.052, 0.052):
                        for dy in (-0.052, 0.052):
                            dp = math.hypot(u - (qx + dx), v - (qy + dy)) - 0.032
                            if dp < 0.008:
                                col = _lerp3(col, qcols[qidx], _aa(dp, size))
        # Center 3D die badge.
        dd = _sd_rbox(u, v, 0.50, 0.52, 0.135, 0.135, 0.04)
        if dd < 0.012:
            dcol = _lerp3((235, 230, 218), (255, 255, 255), _clamp(1.0 - v))
            if dd > -0.022:
                dcol = (242, 189, 66)
            col = _lerp3(col, dcol, _aa(dd, size))
            for px, py in ((0.44, 0.46), (0.56, 0.46), (0.50, 0.52), (0.44, 0.58), (0.56, 0.58)):
                dp = math.hypot(u - px, v - py) - 0.021
                if dp < 0.006:
                    col = _lerp3(col, (224, 34, 52) if (px == 0.50) else (28, 32, 48), _aa(dp, size))
        # Top Royal Crown overlapping upper rim.
        cr = _draw_crown_px(u, v, 0.50, 0.17, 0.36)
        if cr and cr[3] > 0.01:
            col = _lerp3(col, cr[:3], cr[3])
        return (col[0], col[1], col[2], 1.0)

    c.paint(icon_fn)
    c.save(os.path.join(ROOT, "icon.png"))


if __name__ == "__main__":
    make_sounds()
    make_textures()
    make_dice_faces()
    make_ui_icons()
    make_icon()
    print("Assets generated in", ROOT)
