extends SceneTree

## Headless rules test: godot --headless --path . --script scripts/test_engine.gd

var failures := 0


func check(cond: bool, name: String) -> void:
	if cond:
		print("  ok: ", name)
	else:
		failures += 1
		printerr("  FAIL: ", name)


func _init() -> void:
	var Engine = load("res://scripts/ludo_engine.gd")
	print("SYBER Ludo engine tests")

	# Board path continuity: 52 distinct cells, each step adjacent
	# (allowing the 4 standard diagonal corner turns).
	var seen := {}
	var diagonal_turns := 0
	for i in range(52):
		var c: Array = Engine.TRACK[i]
		seen[str(c)] = true
		var n: Array = Engine.TRACK[(i + 1) % 52]
		var dx: int = abs(n[0] - c[0])
		var dy: int = abs(n[1] - c[1])
		if dx == 1 and dy == 1:
			diagonal_turns += 1
		else:
			check(dx + dy == 1, "track step %d adjacent" % i)
	check(seen.size() == 52, "52 distinct track cells")
	check(diagonal_turns == 4, "4 diagonal corner turns (got %d)" % diagonal_turns)
	for p in range(4):
		var start: Array = Engine.TRACK[Engine.START_OFFSET[p]]
		check(Engine.absolute_cell(p, 0) == Engine.START_OFFSET[p], "start offset player %d" % p)
		check(start.size() == 2, "start cell exists player %d" % p)
		# Home column entry adjacent to progress-50 cell.
		var c50: Array = Engine.TRACK[Engine.absolute_cell(p, 50)]
		var h0: Array = Engine.HOME_COLUMNS[p][0]
		check(abs(h0[0] - c50[0]) + abs(h0[1] - c50[1]) == 1, "home entry adjacent player %d" % p)

	var e = Engine.new()

	# Leave base only on 6.
	e.reset()
	e.roll_dice_value(5)
	check(e.phase == Engine.PHASE_PASS, "no move without 6 from base")
	e.pass_turn()
	check(e.turn == 1, "turn passed to Green")
	e.reset()
	e.roll_dice_value(6)
	check(e.phase == Engine.PHASE_MOVE, "6 from base can move")
	var r: Dictionary = e.apply_move(0)
	check(e.tokens[0][0] == 0, "token entered at progress 0")
	check(r["extra_turn"], "extra turn on 6")
	check(e.turn == 0, "still Red turn after 6")

	# Overshoot blocked, exact finish works.
	e.reset()
	e.tokens[0][0] = 54
	e.tokens[0][1] = 56
	e.tokens[0][2] = 56
	e.tokens[0][3] = 56
	e.roll_dice_value(3)
	check(not e.current_legal_moves().has(0), "overshoot blocked")
	e.phase = Engine.PHASE_ROLL
	e.roll_dice_value(2)
	check(e.current_legal_moves().has(0), "exact roll can finish")
	r = e.apply_move(0)
	check(r["won"] and e.winner == 0, "winner detected")

	# Capture + extra turn; safe cell prevents capture.
	e.reset()
	e.tokens[0][0] = 10 # Red absolute 10
	e.tokens[1][0] = 49 # Green absolute (13+49)%52 = 10 -> same cell setup below
	e.tokens[1][0] = 50 # Green absolute 11
	e.tokens[0][0] = 8 # Red absolute 8 (safe) - move to 11 with roll 3
	e.roll_dice_value(3)
	r = e.apply_move(0)
	check(r["captured"] == 1, "capture works")
	check(e.tokens[1][0] == Engine.BASE, "captured token back to base")
	check(r["extra_turn"], "extra turn on capture")
	e.reset()
	e.tokens[0][0] = 5
	e.tokens[1][0] = 47 # Green absolute (13+47)%52 = 8 (safe star)
	e.roll_dice_value(3) # Red 5 -> 8 safe cell
	r = e.apply_move(0)
	check(r["captured"] == 0, "safe cell prevents capture")
	check(e.tokens[1][0] == 47, "safe token untouched")

	# Three sixes forfeit.
	e.reset()
	e.tokens[0][0] = 0
	e.roll_dice_value(6)
	e.apply_move(0)
	e.roll_dice_value(6)
	e.apply_move(0)
	e.roll_dice_value(6)
	check(e.phase == Engine.PHASE_PASS, "third six forfeits")
	e.pass_turn()
	check(e.turn == 1, "turn passed after three sixes")

	# Active seats subset: 2P Red vs Yellow rotation.
	e.reset_game([true, false, true, false], 0)
	check(e.active_count() == 2, "2P active count")
	e.roll_dice_value(5)
	e.pass_turn()
	check(e.turn == 2, "2P rotation skips inactive")

	# AI picks capture.
	e.reset()
	e.tokens[1][0] = 0 # Green token in base, dice 6: leave base is good
	e.tokens[1][1] = 8 # Green absolute 21
	e.tokens[0][0] = 24 # Red absolute 24; Green +3 -> 24 capture
	e.turn = 1
	var choice: int = e.choose_ai_move(1, 3)
	check(choice == 1, "AI chooses capture (got %d)" % choice)

	if failures == 0:
		print("ENGINE TESTS PASS")
		quit(0)
	else:
		printerr("ENGINE TESTS FAILED: ", failures)
		quit(1)
