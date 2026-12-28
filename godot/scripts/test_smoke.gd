extends SceneTree

## Headless smoke test: loads main scene, starts a VS Computer game,
## plays human rolls/moves while AI turns run, checks state progresses.
## godot --headless --path . --script scripts/test_smoke.gd


func _init() -> void:
	Engine.time_scale = 25.0
	var scene = load("res://scenes/main.tscn").instantiate()
	root.add_child(scene)
	await create_timer(0.5).timeout
	scene.setup_mode = "computer"
	scene.player_count = 4
	scene.human_color = 0
	scene.rng.seed = 42
	scene.engine._rng.seed = 42
	scene.start_local_game()
	await create_timer(0.5).timeout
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
	print("smoke: actions=", actions, " tokens_out=", out_of_base,
		" turn=", scene.engine.turn, " winner=", scene.engine.winner)
	if actions >= 3 and out_of_base >= 1:
		print("SMOKE TEST PASS")
		quit(0)
	else:
		printerr("SMOKE TEST FAIL")
		quit(1)
