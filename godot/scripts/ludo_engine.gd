class_name LudoEngine
extends RefCounted

## Pure GDScript Ludo rules + AI. Mirrors the Java engine and the Python
## online server exactly; keep all three in sync.
## Players: 0=Red, 1=Green, 2=Yellow, 3=Blue. Four tokens each.
## Token progress: -1 = base, 0 = start cell, 0..50 main track,
## 51..55 home column, 56 = finished.

const RED := 0
const GREEN := 1
const YELLOW := 2
const BLUE := 3

const PLAYER_NAMES := ["Red", "Green", "Yellow", "Blue"]
const START_OFFSET := [0, 13, 26, 39]
const SAFE_CELLS := [0, 8, 13, 21, 26, 34, 39, 47]

const BASE := -1
const FINISHED := 56

const PHASE_ROLL := 0
const PHASE_MOVE := 1
const PHASE_PASS := 2
const PHASE_FINISHED := 3

## Main track cells as [column, row] on the 15x15 board.
const TRACK := [
	[1, 6], [2, 6], [3, 6], [4, 6], [5, 6],
	[6, 5], [6, 4], [6, 3], [6, 2], [6, 1], [6, 0],
	[7, 0], [8, 0],
	[8, 1], [8, 2], [8, 3], [8, 4], [8, 5],
	[9, 6], [10, 6], [11, 6], [12, 6], [13, 6], [14, 6],
	[14, 7], [14, 8],
	[13, 8], [12, 8], [11, 8], [10, 8], [9, 8],
	[8, 9], [8, 10], [8, 11], [8, 12], [8, 13], [8, 14],
	[7, 14], [6, 14],
	[6, 13], [6, 12], [6, 11], [6, 10], [6, 9],
	[5, 8], [4, 8], [3, 8], [2, 8], [1, 8], [0, 8],
	[0, 7], [0, 6],
]

## Home columns, progress 51..55, per player.
const HOME_COLUMNS := [
	[[1, 7], [2, 7], [3, 7], [4, 7], [5, 7]],
	[[7, 1], [7, 2], [7, 3], [7, 4], [7, 5]],
	[[13, 7], [12, 7], [11, 7], [10, 7], [9, 7]],
	[[7, 13], [7, 12], [7, 11], [7, 10], [7, 9]],
]

## Base token centres in grid units (cell centres are at x+0.5).
const BASE_POSITIONS := [
	[[1.5, 1.5], [3.5, 1.5], [1.5, 3.5], [3.5, 3.5]],
	[[10.5, 1.5], [12.5, 1.5], [10.5, 3.5], [12.5, 3.5]],
	[[10.5, 10.5], [12.5, 10.5], [10.5, 12.5], [12.5, 12.5]],
	[[1.5, 10.5], [3.5, 10.5], [1.5, 12.5], [3.5, 12.5]],
]

var tokens: Array = []
var active: Array = [true, true, true, true]
var turn: int = RED
var dice: int = 0
var phase: int = PHASE_ROLL
var winner: int = -1
var consecutive_sixes: int = 0
var last_message: String = ""

var _rng := RandomNumberGenerator.new()


func _init() -> void:
	_rng.randomize()
	reset()


func reset() -> void:
	reset_game([true, true, true, true], RED)


func reset_game(active_seats: Array, first_turn: int) -> void:
	tokens.clear()
	for p in range(4):
		active[p] = true if active_seats.is_empty() else bool(active_seats[p])
		var row: Array = []
		for t in range(4):
			row.append(BASE)
		tokens.append(row)
	if active_count() == 0:
		active = [true, true, true, true]
	turn = first_turn if active[first_turn] else next_active_seat(first_turn)
	dice = 0
	phase = PHASE_ROLL
	winner = -1
	consecutive_sixes = 0
	last_message = PLAYER_NAMES[turn] + " to roll"


func active_count() -> int:
	var count := 0
	for p in range(4):
		if active[p]:
			count += 1
	return count


func next_active_seat(from_seat: int) -> int:
	for i in range(1, 5):
		var seat := (from_seat + i) % 4
		if active[seat]:
			return seat
	return from_seat


static func is_safe_cell(absolute_cell: int) -> bool:
	return SAFE_CELLS.has(absolute_cell)


static func absolute_cell(player: int, progress: int) -> int:
	if progress < 0 or progress > 50:
		return -1
	return (START_OFFSET[player] + progress) % 52


static func can_move_token(board: Array, player: int, token: int, dice_value: int) -> bool:
	var progress: int = board[player][token]
	if progress == FINISHED:
		return false
	if progress == BASE:
		return dice_value == 6
	return progress + dice_value <= FINISHED


static func legal_moves(board: Array, player: int, dice_value: int) -> Array:
	var moves: Array = []
	for t in range(4):
		if can_move_token(board, player, t, dice_value):
			moves.append(t)
	return moves


func current_legal_moves() -> Array:
	if phase != PHASE_MOVE:
		return []
	return legal_moves(tokens, turn, dice)


func roll_dice() -> int:
	return roll_dice_value(_rng.randi_range(1, 6))


func roll_dice_value(value: int) -> int:
	if phase != PHASE_ROLL or winner != -1:
		return dice
	dice = value
	if value == 6:
		consecutive_sixes += 1
	else:
		consecutive_sixes = 0
	if consecutive_sixes >= 3:
		phase = PHASE_PASS
		last_message = PLAYER_NAMES[turn] + " rolled three sixes - turn lost"
		return dice
	var moves := legal_moves(tokens, turn, dice)
	if moves.is_empty():
		phase = PHASE_PASS
		last_message = PLAYER_NAMES[turn] + " rolled %d - no move" % dice
	else:
		phase = PHASE_MOVE
		last_message = PLAYER_NAMES[turn] + " rolled %d" % dice
	return dice


func pass_turn() -> void:
	if phase != PHASE_PASS:
		return
	consecutive_sixes = 0
	turn = next_active_seat(turn)
	phase = PHASE_ROLL
	last_message = PLAYER_NAMES[turn] + " to roll"


## Applies a move for the current player. Returns a Dictionary describing
## the move, or an empty Dictionary if the move is not legal right now.
func apply_move(token: int) -> Dictionary:
	if phase != PHASE_MOVE or winner != -1:
		return {}
	if token < 0 or token > 3:
		return {}
	if not can_move_token(tokens, turn, token, dice):
		return {}

	var result := {
		"player": turn,
		"token": token,
		"from": tokens[turn][token],
		"to": 0,
		"captured": 0,
		"finished_token": false,
		"extra_turn": false,
		"won": false,
	}
	var from_progress: int = tokens[turn][token]
	var to := 0 if from_progress == BASE else from_progress + dice
	tokens[turn][token] = to
	result["to"] = to
	result["finished_token"] = to == FINISHED

	var cell := absolute_cell(turn, to)
	if cell >= 0 and not is_safe_cell(cell):
		for p in range(4):
			if p == turn:
				continue
			for t in range(4):
				if absolute_cell(p, tokens[p][t]) == cell:
					tokens[p][t] = BASE
					result["captured"] += 1

	if finished_count(turn) == 4:
		winner = turn
		phase = PHASE_FINISHED
		result["won"] = true
		result["extra_turn"] = false
		last_message = PLAYER_NAMES[turn] + " wins the game"
		return result

	result["extra_turn"] = dice == 6 or result["captured"] > 0 or result["finished_token"]
	if result["captured"] > 0:
		last_message = PLAYER_NAMES[turn] + " captured %d token(s)" % result["captured"]
	elif result["finished_token"]:
		last_message = PLAYER_NAMES[turn] + " brought a token home"
	elif from_progress == BASE:
		last_message = PLAYER_NAMES[turn] + " entered a token"
	else:
		last_message = PLAYER_NAMES[turn] + " moved"

	if not result["extra_turn"]:
		consecutive_sixes = 0
		turn = next_active_seat(turn)
	phase = PHASE_ROLL
	return result


func finished_count(player: int) -> int:
	var count := 0
	for t in range(4):
		if tokens[player][t] == FINISHED:
			count += 1
	return count


## Board centre coordinates (grid units) for drawing a token.
static func token_position(player: int, token: int, progress: int) -> Vector2:
	if progress == BASE:
		var bp: Array = BASE_POSITIONS[player][token]
		return Vector2(bp[0], bp[1])
	if progress == FINISHED:
		var offsets := [Vector2(-0.55, 0), Vector2(0, -0.55), Vector2(0.55, 0), Vector2(0, 0.55)]
		var slot := (token - 1.5) * 0.32
		var x: float = 7.5 + offsets[player].x + (0.0 if player % 2 == 0 else slot)
		var y: float = 7.5 + offsets[player].y + (slot if player % 2 == 0 else 0.0)
		return Vector2(x, y)
	var cell: Array
	if progress <= 50:
		cell = TRACK[absolute_cell(player, progress)]
	else:
		cell = HOME_COLUMNS[player][progress - 51]
	return Vector2(cell[0] + 0.5, cell[1] + 0.5)


## Chooses a move for an AI player. Returns -1 when there is no legal move.
func choose_ai_move(player: int, dice_value: int) -> int:
	var moves := legal_moves(tokens, player, dice_value)
	if moves.is_empty():
		return -1
	var best_token: int = moves[0]
	var best_score := -1e9
	for token in moves:
		var score := _score_move(player, token, dice_value) + _rng.randf() * 3.0
		if score > best_score:
			best_score = score
			best_token = token
	return best_token


func _score_move(player: int, token: int, dice_value: int) -> float:
	var from_progress: int = tokens[player][token]
	var to := 0 if from_progress == BASE else from_progress + dice_value
	var score := float(to) * 0.5

	if from_progress == BASE:
		score += 70.0  # exit home
	if to == FINISHED:
		score += 110.0  # finish token
	if to >= 51 and from_progress < 51 and from_progress != BASE:
		score += 40.0  # enter home column

	var to_cell := absolute_cell(player, to)
	if to_cell >= 0:
		if is_safe_cell(to_cell):
			score += 90.0  # land on safe star
		else:
			var victims := 0
			for p in range(4):
				if p == player:
					continue
				for t in range(4):
					if absolute_cell(p, tokens[p][t]) == to_cell:
						victims += 1
			if victims > 0:
				score += 140.0 + victims * 15.0  # capture (top priority)
			if _is_threatened(player, to_cell):
				score -= 15.0

	var from_cell := absolute_cell(player, from_progress)
	if from_cell >= 0 and not is_safe_cell(from_cell) and _is_threatened(player, from_cell):
		score += 35.0  # escape danger
	return score


func _is_threatened(player: int, cell: int) -> bool:
	for p in range(4):
		if p == player:
			continue
		for t in range(4):
			var opp_cell := absolute_cell(p, tokens[p][t])
			if opp_cell < 0:
				continue
			var distance := (cell - opp_cell + 52) % 52
			if distance >= 1 and distance <= 6:
				return true
	return false
