extends SceneTree

## Headless smoke test: offline-first build.
## - Online entry points show Coming Soon popup, no network, no crash.
## - VS Computer game progresses (human rolls/moves + AI turns).
## - Local pass-and-play starts with custom names; stacked tokens fan out.
## godot --headless --path . --script scripts/test_smoke.gd


func _init() -> void:
	Engine.time_scale = 25.0
	var scene = load("res://scenes/main.tscn").instantiate()
	root.add_child(scene)
	await create_timer(0.5).timeout
	var failures: Array = []

	# 1) Online gated: popup shows, still on home, no room created.
	scene.show_screen("home")
	scene.start_quick_join()
	await create_timer(0.2).timeout
	if not scene.coming_soon_overlay.visible:
		failures.append("coming soon popup not visible")
	if scene.room_code != "":
		failures.append("online room created despite gate")
	scene.coming_soon_overlay.visible = false
	scene.start_create_private()
	scene.start_join_room("ABC123")
	await create_timer(0.2).timeout
	if scene.current_screen != "home":
		failures.append("online gate left home screen")
	scene.coming_soon_overlay.visible = false
	print("smoke: online gate ok")

	# 2) VS Computer with custom name.
	scene.setup_mode = "computer"
	scene.player_count = 4
	scene.human_color = 0
	scene.custom_names = ["Hero", "", "", ""]
	scene.rng.seed = 42
	scene.engine._rng.seed = 42
	scene.start_local_game()
	await create_timer(0.5).timeout
	if scene.seat_names[0] != "Hero":
		failures.append("custom name not applied: " + str(scene.seat_names[0]))
	var actions := 0
	for i in range(120):
		await create_timer(0.4).timeout
		if scene.engine.winner != -1:
			break
		if scene.can_human_roll():
			scene.do_local_roll()
			actions += 1
		elif scene.can_human_move():
			var moves: Array = scene.engine.current_legal_moves()
			if not moves.is_empty():
				scene.do_local_move(int(moves[0]))
				actions += 1
	var out_of_base := 0
	for p in range(4):
		for t in range(4):
			if scene.engine.tokens[p][t] != -1:
				out_of_base += 1
	print("smoke: computer actions=", actions, " tokens_out=", out_of_base,
		" turn=", scene.engine.turn, " winner=", scene.engine.winner)
	if actions < 3 or out_of_base < 1:
		failures.append("computer game did not progress")

	# 3) Local pass-and-play 2P, both human, custom names.
	scene.setup_mode = "local"
	scene.player_count = 2
	scene.local_seat_human = [true, true, false, false]
	scene.custom_names = ["Ali", "Sara", "", ""]
	scene.start_local_game()
	await create_timer(0.5).timeout
	if scene.seat_names[0] != "Ali" or scene.seat_names[2] != "Sara":
		failures.append("local names wrong: " + str(scene.seat_names))
	if scene.seat_ai[0] or scene.seat_ai[2]:
		failures.append("local seats should both be human")
	print("smoke: local 2P ok, seats=", scene.seat_names)

	# 4) Stacking: 4 tokens on one tile get distinct positions.
	for t in range(4):
		scene.display_tokens[0][t] = 10
	scene.snap_tokens()
	var seen := {}
	for t in range(4):
		seen[str(scene.token_pos[0][t])] = true
	if seen.size() != 4:
		failures.append("stacked tokens not fanned out: " + str(seen.size()))
	print("smoke: stacking distinct positions=", seen.size())

	# 5) v3.3 themes + Friendly Vibe toggle.
	for tname in ["Royal King", "Syber Neon", "Luxury Gold"]:
		scene.apply_ui_theme(tname)
		await create_timer(0.3).timeout
		if scene.theme_name != tname:
			failures.append("theme switch failed: " + tname)
		if scene.current_screen != "home":
			failures.append("theme switch left home: " + scene.current_screen)
	print("smoke: themes ok, current=", scene.theme_name)
	scene.vibe_on = false
	scene.vibe_toast("test line")
	await create_timer(0.2).timeout
	if scene.vibe_card != null and scene.vibe_card.visible:
		failures.append("vibe toast shown while toggle off")
	scene.vibe_on = true
	scene.vibe_toast("Ajao yaar, aaj board pe raaj karte hain!")
	await create_timer(0.2).timeout
	if scene.vibe_card == null or not scene.vibe_card.visible:
		failures.append("vibe toast not shown while toggle on")
	print("smoke: vibe toggle ok")

	if failures.is_empty():
		print("SMOKE TEST PASS")
		quit(0)
	else:
		for f in failures:
			printerr("smoke fail: ", f)
		printerr("SMOKE TEST FAIL")
		quit(1)
