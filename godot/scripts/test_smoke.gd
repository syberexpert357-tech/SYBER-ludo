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
	await process_frame
	if scene.vibe_card == null or not scene.vibe_card.visible:
		failures.append("vibe toast not shown while toggle on")
	print("smoke: vibe toggle ok")

	# 6) v3.4/v4.0 shop unlock/equip + persistence.
	scene.coins = 5000
	scene.gems = 100
	scene.owned_tokens = ["classic"]
	scene.owned_dice = ["ivory"]
	scene.equipped_token = "classic"
	scene.equipped_dice = "ivory"
	scene.open_shop("tokens")
	await create_timer(0.3).timeout
	if scene.current_screen != "shop":
		failures.append("shop did not open")
	scene.buy_or_equip("tokens", scene.TOKEN_STYLES[1])  # Crystal Jewel 1500
	if scene.equipped_token != "crystal" or not scene.owned_tokens.has("crystal"):
		failures.append("crystal token not unlocked/equipped")
	if scene.coins != 3500:
		failures.append("crystal price not deducted: " + str(scene.coins))
	scene.buy_or_equip("dice", scene.DICE_STYLES[2])  # Neon Cube 40 gems
	if scene.equipped_dice != "neon" or scene.gems != 60:
		failures.append("neon dice not unlocked/equipped")
	var cfg := ConfigFile.new()
	if cfg.load("user://save.cfg") != OK or str(cfg.get_value("shop", "equipped_token", "")) != "crystal":
		failures.append("shop equip not persisted in save.cfg")
	scene.open_shop("themes")
	await create_timer(0.3).timeout
	print("smoke: shop ok, token=", scene.equipped_token, " dice=", scene.equipped_dice)

	# 7) Daily bonus + spin wheel cooldown persistence.
	scene.last_daily_unix = 0
	var before_coins: int = scene.coins
	scene.claim_daily_bonus()
	if scene.coins != before_coins + 100:
		failures.append("daily bonus +100 not granted")
	scene.claim_daily_bonus()
	if scene.coins != before_coins + 100:
		failures.append("daily bonus granted twice inside cooldown")
	scene.last_spin_unix = 0
	scene.spin_wheel()
	await create_timer(3.2).timeout
	if scene.coins <= before_coins + 100:
		failures.append("spin wheel reward not granted")
	scene.spin_overlay.visible = false
	print("smoke: daily+spin ok, coins=", scene.coins)

	# 8) Multi-human resign deactivates active seat, match continues.
	scene.setup_mode = "local"
	scene.player_count = 4
	scene.local_seat_human = [true, true, true, true]
	scene.custom_names = ["A", "B", "C", "D"]
	scene.start_local_game()
	await create_timer(0.4).timeout
	var resigning: int = scene.engine.turn
	scene.resign_game()
	if scene.seat_active[resigning]:
		failures.append("resigned seat still active")
	if scene.engine.winner != -1:
		failures.append("multi-human resign ended match early")
	print("smoke: resign ok, seat=", resigning, " turn=", scene.engine.turn)

	# 9) quit_to_home resets animation/pause/timer (freeze bug).
	scene.animating = true
	scene.paused_game = true
	scene.turn_timer_active = true
	scene.quit_to_home()
	if scene.animating or scene.paused_game or scene.turn_timer_active:
		failures.append("quit_to_home did not reset animating/paused/timer")
	if scene.current_screen != "home":
		failures.append("quit_to_home did not go home")
	print("smoke: quit reset ok")

	scene.queue_free()
	await process_frame
	await process_frame

	if failures.is_empty():
		print("SMOKE TEST PASS")
		quit(0)
	else:
		for f in failures:
			printerr("smoke fail: ", f)
		printerr("SMOKE TEST FAIL")
		quit(1)
