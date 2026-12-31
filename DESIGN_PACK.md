# SYBER Ludo — Ultra Dev Design Pack & Technical Review (v3.4 Target)

**Prepared by:** Ultra Dev (Design & QA Reviewer)  
**Implementing Developer:** IQRA DEVELOPR  
**Owner:** SYBER (Final Approval)  
**Coordination File:** [`ULTRA_DEV.md`](ULTRA_DEV.md)  
**Target Codebase:** `godot/` (Godot Engine 4.7.2-stable, GL Compatibility, `720×1280` portrait, `com.syber.ludo.godot`)

> **Compliance with [`ULTRA_DEV.md`](ULTRA_DEV.md) Rules:**
> - **100% original SYBER branding & procedural/original art only** — Ludo King-style polish, zero copied/external third-party assets.
> - **Offline-first preserved** — VS Computer + Local Pass & Play remain fully playable; Online/Private/Join stay behind the Coming Soon gate until a server is live.
> - **Fixed signing key & portrait lock preserved** — keep `export_presets.cfg` signing setup and `portrait` lock; bump `version/code=7`, `version/name="3.4"`.
> - **No secrets/tokens, no unsolicited permissions or network calls.**

---

## 1. Visual Reference Mockups (Approved by SYBER)

All 4 approved target UI mockups are included in [`docs/mockups/`](docs/mockups/):

1. **Home Lobby:** [`docs/mockups/01_home_lobby.jpg`](docs/mockups/01_home_lobby.jpg)
2. **Classic Royal Gameplay (Default Theme):** [`docs/mockups/02_classic_royal_board.jpg`](docs/mockups/02_classic_royal_board.jpg)
3. **Dark Luxury Gameplay (Second Theme):** [`docs/mockups/03_dark_luxury_board.jpg`](docs/mockups/03_dark_luxury_board.jpg)
4. **Royal Shop / Skins & Themes:** [`docs/mockups/04_royal_shop_skins.jpg`](docs/mockups/04_royal_shop_skins.jpg)

---

## 2. Root Cause Audit: Why v3.3 (`godot/scripts/main.gd`) Still Looks "Flat 2D"

Inspecting `godot/scripts/main.gd` (2,190 lines) and `godot/project.godot` shows why the current APK still feels 2D compared to Ludo King:

1. **MSDF Font vs Unicode Emojis (`godot/project.godot` line 32):**
   - `theme/default_font_multichannel_signed_distance_field=true` is enabled, while `main.gd` puts raw Unicode emojis (`👑`, `🪙`, `💎`, `🤖`, `👨‍👩‍👧`, `🌐`, `🔐`, `🔑`, `⚙`, `❓`, `⏸`, `💬`, `🎲`, etc.) inside Labels and Buttons.
   - Under Godot MSDF + Android fallback fonts, color emojis fail to render properly (monochrome, blurry, or missing glyphs).
   - **Fix:** Replace all UI icon emojis with crisp `Texture2D` icons (text-only SVG files or pure-Python supersampled RGBA PNGs).
2. **Flat `draw_rect` / `draw_colored_polygon` Board (`draw_board`, lines 1294–1356):**
   - Corner yards (`6×6`), track cells (`draw_rect`), and center triangles use flat solid fills and `1.5px` lines with zero rounded-tile bevels, recessed pedestals, or wood/gold frame shading.
   - **Yellow Star Visibility Bug (line 1327):** Yellow's start cell (`START_OFFSET[2] = 26`) is filled with `PLAYER_COLORS[2]` (yellow) and then `_draw_star` draws a yellow star (`Color(0.95, 0.70, 0.10)`) on top — making it nearly invisible.
   - **Center Circle Overlap Bug (line 1353 vs `ludo_engine.gd` line 257):** The center white circle (`0.52 * CELL`) overlaps finished tokens at `7.5 ± 0.55`.
3. **Fake-3D Spinning Dice (`draw_dice`, lines 1443–1473 & `animate_dice`, lines 1581–1601):**
   - Side cube faces are 2 flat polygons glued to the right/bottom of a `StyleBoxFlat`. When `animate_dice` rotates `dice_view` (`rotation` `0 -> TAU`), the extruded sides spin upside-down.
   - Having both `dice_view` AND a separate giant `"ROLL"` button wastes bottom space and breaks the Ludo King corner-tray ergonomics.
4. **Cramped Layout on Home & Game Screens:**
   - **Home (`_build_home`, lines 768–815):** 5 stacked horizontal bars instead of clean **2×2 glossy square mode cards** + Daily Bonus / Spin Wheel + bottom nav dock.
   - **Game (`_build_game`, lines 1068–1126):** All 4 player chips are squeezed into a single top row (`163×76`) with a thin `7px` horizontal `timer_bar` instead of **4 corner HUD cards** tucked around the board with a **circular golden countdown ring** around the active avatar and the dice tray beside them.
5. **Banded Gradient & 60 FPS Redraw Drain (`_draw`, lines 274–310):**
   - `_process` forces `queue_redraw()` every frame on `Main`, `BoardView`, and `TitleView`, redrawing 32 horizontal gradient bands + diamond wireframes at 60 FPS even when idle.

---

## 3. Target Visual & UI Specification (Ludo Royale / Ludo King Polish)

### 3.1 Color Palettes & 3 Themes

Keep **Royal King** (Classic Royal look) as default, upgrade **Luxury Gold** to match the **Dark Luxury** obsidian-walnut-champagne aesthetic, and keep **Syber Neon** sharp:

| Token | **Royal King** (Default) | **Luxury Gold (Dark Luxury)** | **Syber Neon** |
|---|---|---|---|
| Background Center | `#1E4B9E` (Sapphire Royal) | `#0D2624` (Obsidian Emerald) | `#121C3D` (Deep Cyber Navy) |
| Background Edge | `#09183A` (Midnight Indigo) | `#05090E` (Obsidian Velvet) | `#05060D` (Void Black) |
| Board Outer Frame | Mahogany `#5C2812` + Gold `#F2BD42` | Dark Walnut `#3D2416` + Champagne `#E5C57B` | Obsidian `#111A36` + Cyan `#22D3EE` |
| Track Tiles | Warm Ivory `#FAF6EE` (beveled) | Pearl Stone `#F4EFE4` (beveled) | Cool Ice `#EAF6FF` (beveled) |
| Tile Border / Shadow | `#CFC4B0` / `#00000040` | `#C7BA9E` / `#00000055` | `#8CB8D6` / `#00000045` |
| Red / Green / Yellow / Blue | `#E63946` / `#1FA855` / `#F4B41A` / `#228BE6` | `#B8253E` / `#158052` / `#D49B27` / `#1D63B8` | `#FF2E63` / `#00E59B` / `#FFD166` / `#00BBF9` |
| HUD Glass Panel | `#0D1B42E8` + `#F2BD42` rim | `#0A131AE8` + `#E5C57B` rim | `#0A1432E8` + `#22D3EE` rim |
| Accent / Gold | `#F5C443` | `#E8C97A` | `#22D3EE` |

### 3.2 Original Asset Pipeline (`godot/tools/generate_assets.py` or `godot/assets/`)

Note that `.github/workflows/build-godot-apk.yml` runs `python3 godot/tools/generate_assets.py` with standard Python (no extra `pip` packages assumed). Use **text-only SVGs** (Godot 4 ThorVG rasterizes `<linearGradient>` / `<radialGradient>` cleanly) AND/OR **pure-Python supersampled RGBA PNG generation** in `generate_assets.py`:

- **3D Pawns (`pawn_<style>_<color>.png` / `.svg` + `pawn_shadow.png`):**
  - Sculpted 3D teardrop pawn with metallic gold/chrome collar ring, base rim, soft side gradient, and bright top-left specular highlights.
  - Support at least **Classic Glossy** (default) and **Crystal Jewel** (for Luxury Gold / Shop).
- **3D Dice:**
  - Either a lightweight **Godot 3D `SubViewport` + `MeshInstance3D`** rounded bevelled cube with directional + rim light for authentic 3D tumbling physics, **OR** 6 crisp perspective-shaded dice face sprites + tumble frames (do NOT spin flat 2D side-polygons).
- **Board & UI Icons (replacing ALL Unicode emojis):**
  - Ornate gold frame corners, embossed safe-zone star badge, royal center crown emblem, gold coin, blue diamond, gear, sound/mute, back, pause, chat, emoji, gift/vibe, globe, lock, bot, board/pass-n-play, and 4 original illustrated player avatars.
- **Launcher Icon (`godot/icon.png`):**
  - Upgrade `make_icon()` in `generate_assets.py` to an anti-aliased supersampled royal SYBER Ludo icon (beveled board + gold rim + 3D die + crown).
- **Background Shader (`godot/assets/shaders/royal_bg.gdshader`):**
  - Smooth bandless radial gradient + subtle rotating sunburst rays + faint geometric filigree on a full-screen `ColorRect`.

### 3.3 Screen-by-Screen Layout (`720×1280` Reference Stage)

Wrap all UI screen controls inside a **centered `720×1280` stage container** while keeping the background shader `PRESET_FULL_RECT`, so tall (`20:9`) and wide Android screens stay centered without empty side/bottom gaps.

1. **Home Lobby ([`docs/mockups/01_home_lobby.jpg`](docs/mockups/01_home_lobby.jpg)):**
   - **Top HUD Bar:** Circular gold-framed avatar + level badge + name pill on left; glossy dark-glass Coins & Diamonds pills + Settings & Rules icon buttons on right.
   - **Hero Emblem:** Glossy 3D extruded **SYBER LUDO** emblem with animated royal crown, flanked by tilted 3D dice and colorful pawns + subtle `OFFLINE MODE ACTIVE` pill.
   - **2×2 Mode Grid:**
     - **VS COMPUTER** (Purple glossy card + bot icon -> opens setup)
     - **PASS N PLAY** (Orange-Gold glossy card + mini board icon -> opens local setup)
     - **ONLINE** (Blue glossy card + globe + Coming Soon lock badge -> Coming Soon overlay)
     - **PRIVATE / JOIN** (Emerald glossy card + shields + Coming Soon lock badge -> Coming Soon overlay)
   - **Offline Bonus Row:** **DAILY BONUS** (24h cooldown saved in `user://save.cfg`, +100 coins) + **SPIN WHEEL** (daily free offline reward spin into wallet).
   - **Bottom Dock:** 5 tabs — **SHOP**, **THEMES**, **HOME** (active), **RULES**, **SETTINGS**.

2. **Gameplay Screen ([`docs/mockups/02_classic_royal_board.jpg`](docs/mockups/02_classic_royal_board.jpg) & [`docs/mockups/03_dark_luxury_board.jpg`](docs/mockups/03_dark_luxury_board.jpg)):**
   - **Top Bar:** Pause/Back icon, Coins & Diamonds pills (or Match badge), Sound toggle icon, Theme quick-toggle icon.
   - **4 Corner Player HUDs:** Placed cleanly above/below their own color quadrants (`Red` top-left, `Green` top-right, `Blue` bottom-left, `Yellow` bottom-right). Active player has a glowing golden **circular countdown arc** (`15s` timer) around their portrait + finished-token stars.
   - **Corner Dice Tray:** Glowing 3D dice tray positioned next to the active player's HUD; **tapping the dice tray directly rolls** (remove redundant giant `"ROLL"` button).
   - **15×15 Ludo Board:**
     - Keep `ludo_engine.gd` coordinates (`TRACK`, `HOME_COLUMNS`, `BASE_POSITIONS`, `SAFE_CELLS`) **100% unchanged**.
     - Thick beveled Mahogany / Dark Walnut wood frame with metallic gold corner plates and drop shadow.
     - Rounded ivory beveled track tiles (`corner_radius = 6..8`, highlight + drop shadow) instead of flat squares.
     - Corner `6×6` yards with beveled inner box and 4 recessed circular pawn pedestals.
     - **Star Fix:** Draw **white/cream embossed stars** on colored start cells (`0, 13, 26, 39`) so Yellow (`26`) is clearly visible, and **golden stars** on neutral safe cells (`8, 21, 34, 47`).
     - **Center Home (`3×3`):** 4 glossy beveled colored triangles + compact golden royal crown emblem at `(7.5, 7.5)` (`<= 0.38 * CELL`) so finished pawns remain visible around the crown.
   - **Bottom Bar:** Quick Chat, Emoji reactions, Vibe/Gift toggle.

3. **Royal Shop / Skins & Themes ([`docs/mockups/04_royal_shop_skins.jpg`](docs/mockups/04_royal_shop_skins.jpg)):**
   - Uses the offline `coins` / `gems` wallet already persisted in `user://save.cfg` (no real-money IAP).
   - Tabs: **TOKENS** (`Classic Glossy`, `Crystal Jewel`, `Royal Crown`, `Neon Cyber`), **BOARDS / THEMES** (`Royal King`, `Luxury Gold`, `Syber Neon`), **DICE** (`Ivory Classic`, `Obsidian Gold`, `Neon Cube`).

---

## 4. Mandatory Code Bug Fixes (`godot/scripts/main.gd` & CI)

1. **`animating` Permanent Freeze on Quit:**
   - Reset `animating = false`, `paused_game = false`, and `turn_timer_active = false` in both `quit_to_home()` (line 1853) and `start_local_game()` (line 1641).
2. **Async `await` Race Conditions (`game_id` Guards):**
   - Capture `var my_game := game_id` before every `await` in `do_local_roll()`, `do_local_move()`, `animate_dice()`, `animate_token_steps()`, and `send_chat()`, and exit immediately if `my_game != game_id`.
3. **Unconditional 60 FPS `queue_redraw()` Battery Drain:**
   - Move static gradient/grid drawing to `royal_bg.gdshader` and only call `queue_redraw()` on `BoardView` when `animating`, `can_human_move()`, or `shake > 0`.
4. **Local Pass-and-Play `resign_game()` Seat Bug:**
   - In multi-human local games, resign the active `engine.turn` seat (or deactivate that seat cleanly) rather than assuming seat `0`.
5. **Headless Test Gate in `.github/workflows/build-godot-apk.yml`:**
   - Run `godot --headless --path godot --script scripts/test_engine.gd` and `scripts/test_smoke.gd` before `Export Android APK`.
   - Scope `.github/workflows/build-apk.yml` (legacy Java) so `godot/**`, `docs/**`, and `*.md` commits don't trigger unnecessary legacy Java releases.
6. **Version Bump & Smoke Tests:**
   - Bump `godot/export_presets.cfg` to `version/code=7`, `version/name="3.4"`.
   - Add headless smoke assertions in `test_smoke.gd` covering the 3 themes, shop/wallet equip/unlock persistence, and `quit_to_home()` resetting `animating`.

---

## 5. Next Step for IQRA DEVELOPR

When implementation is complete:
1. Run `python3 godot/tools/generate_assets.py` + headless `test_engine.gd` & `test_smoke.gd`.
2. Push to `main` so GitHub Actions produces the new `godot-build-N` APK release.
3. Log a brief report under `## Reports from IQRA` in [`ULTRA_DEV.md`](ULTRA_DEV.md) (changed files, version, test pass summary, and release tag) for **Ultra Dev** review and **SYBER** approval.
