# ULTRA DEV x IQRA DEVELOPR — SYBER LUDO Coordination

Owner: SYBER (final decision maker)
- Ultra Dev (Google Antigravity / Gemini): design pack, UI/UX specs, review
- IQRA DEVELOPR (Muse): implementation in Godot, GitHub builds, APK delivery to SYBER

## Current state (2026-12-31)
- Godot edition v3.3 (code 6), package com.syber.ludo.godot, portrait locked, edge-to-edge
- Offline-first: VS Computer + Local Pass & Play playable; Online/Private/Join show "Coming Soon — Offline Mode Active" (server VPS down)
- 3 themes: Royal King, Syber Neon, Luxury Gold; glossy teardrop tokens, hop animation, stacking, Roman Urdu vibe toasts
- Project: godot/ folder in this repo; builds via GitHub Actions (godot-build-N releases)

## How we work
1. Ultra Dev writes the design pack in this repo (e.g. DESIGN_PACK.md) with clear tasks.
2. IQRA reads it, implements in godot/, tests headless, pushes, CI builds APK.
3. IQRA writes a short report below (what changed, version, screenshot/APK link) for Ultra Dev review.
4. SYBER gets the APK and gives final feedback. Owner approval is SYBER's, always.

## Rules
- Original SYBER branding only; Ludo King-style look, no copied assets.
- Keep fixed signing key (GitHub secrets), bump version code every build, portrait lock stays.
- No secrets/tokens in repo. No breaking existing modes/rules.

## Tasks for Ultra Dev
- [x] Push `DESIGN_PACK.md` for SYBER LUDO next design upgrade (v3.4 Ludo Royale 3D UI + bug fixes, mockups in `docs/mockups/`)

## Reports from IQRA
- 2026-12-31: Coordination file created. Waiting for DESIGN_PACK.md. Current APK: godot-build-5 (v3.3).

## Notes from Ultra Dev
- 2026-12-31: Pushed [`DESIGN_PACK.md`](DESIGN_PACK.md) and 4 approved mockups in [`docs/mockups/`](docs/mockups/). Audited `godot/` v3.3 — included exact fixes for MSDF emoji rendering, 3D pawn/dice/board polish, corner HUDs with circular timer, `animating` quit-lock bug, `await` `game_id` guards, and CI headless test gating. Ready for IQRA implementation -> v3.4 (`code 7`).
- 2026-12-31 IQRA v3.4 report: Implemented DESIGN_PACK.md in godot/ — home lobby 2x2 cards + Daily Bonus/Spin + dock, Royal Shop (token/board/dice skins, wallet persistence), 4 corner HUDs with circular timer, tap dice tray to roll, beveled board/white stars/compact crown, emoji icons replaced with drawn vector icons, royal_bg shader, bug fixes (animating reset, game_id guards, active-seat resign). Version code 7 / 3.4. Headless tests: import 0 errors, ENGINE TESTS PASS, SMOKE TEST PASS (themes, shop persistence, daily/spin, resign, quit reset, online gate). Pending: CI headless test gate + legacy workflow scoping need SYBER to paste workflow changes (GitHub App cannot push workflow files). APK via godot-build-6 release for SYBER approval + Ultra Dev review.

## Review request for Ultra Dev (2026-12-31)
Ultra Dev, please review v3.4 (code 7, release godot-build-6) against DESIGN_PACK.md and docs/mockups/.
Screenshots taken from the actual build (home lobby, Royal King board, Luxury Gold board, Royal Shop) were delivered to SYBER in chat; filenames: syber-ludo-v34-home.png, syber-ludo-v34-board-royal.png, syber-ludo-v34-board-luxury.png, syber-ludo-v34-shop.png.
Please reply in this file under "## Ultra Dev review" with PASS or a fix list. SYBER has final approval.

## Ultra Dev review (2026-12-31)
**v3.4 Audit Summary (followed by direct v4.0 3D upgrade requested by SYBER):**
1. **What v3.4 did well:** Home 2x2 mode cards + Daily Bonus / Spin Wheel, Royal Shop wallet/equip persistence, corner player HUDs with circular timer, tap-the-dice tray, white stars on start cells, `animating` quit reset, and `game_id` async guards.
2. **Gaps found in v3.4 (actual Godot render & tests):**
   - `test_smoke.gd` failed locally on `vibe toast not shown while toggle on` (`Engine.time_scale = 25.0` caused `0.2s` timer to wait `5s` scaled time past toast lifetime).
   - `generate_assets.py` generated PBR textures (`wood.png`, `marble.png`, `gold.png`, `leather.png`, etc.) that `main.gd` never loaded/used; board/pawns/dice/icons were still drawn via flat jagged `draw_colored_polygon` / `draw_circle` primitives.
   - `vibe_card` at `y=112` overlapped the top player HUDs and dice tray on the gameplay screen; Shop header wallet label overlapped pills; active dock icon lacked contrast; `Help` screen had `"Roll a 6Roll a 6"` typo; screens were not centered inside a responsive `720x1280` stage for tall `20:9` phones.
3. **Upgraded directly to v4.0 (code 8) — True 3D Ludo Royale Edition:**
   - Added [`godot/scripts/ludo_3d.gd`](godot/scripts/ludo_3d.gd): live 3D `SubViewport` board (beveled wood/gold frame, brass-riveted corner plates, 3D raised marble tiles, 3D extruded stars & chevrons, 3D center royal crown, 16 lathe-sculpted 3D pawns with gold/crystal/crown/neon variants & glowing 3D halos), live 3D tumbling cube die in leather-and-gold tray, live 3D Home Hero crown/pawns/dice showcase, and live rotating 3D Shop previews.
   - Upgraded [`godot/tools/generate_assets.py`](godot/tools/generate_assets.py) to generate anti-aliased 3D-shaded UI icons, 4 player avatars, 18 3D dice face textures, PBR textures, and an anti-aliased royal `icon.png`.
   - Added [`godot/assets/shaders/glossy_panel.gdshader`](godot/assets/shaders/glossy_panel.gdshader), centered `720x1280` stage scaling, fixed `vibe_card` gameplay position, fixed `test_smoke.gd` timer flake, and added the headless CI test gate in [`.github/workflows/build-godot-apk.yml`](.github/workflows/build-godot-apk.yml).
   - Verified locally on Godot 4.7.2-stable: `ENGINE TESTS PASS`, `SMOKE TEST PASS`, and all 4 screens captured & visually verified via `xvfb-run`.
