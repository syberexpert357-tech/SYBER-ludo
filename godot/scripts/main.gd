extends Control

## SYBER Ludo v4.0 (3D Ludo Royale Edition)
## True 3D board, lathe-sculpted 3D pawns, and 3D tumbling dice via SubViewports,
## paired with SDF glossy shader UI and pure-stdlib anti-aliased PNG assets.

const LudoRules = preload("res://scripts/ludo_engine.gd")
const Ludo3D = preload("res://scripts/ludo_3d.gd")

const PLAYER_COLORS := [
	Color(0.90, 0.22, 0.27), Color(0.18, 0.80, 0.44),
	Color(0.95, 0.77, 0.06), Color(0.20, 0.60, 0.86),
]
const COLOR_NAMES := ["Red", "Green", "Yellow", "Blue"]
const QUICK_CHAT := ["Good luck!", "Nice move!", "Hurry up!", "Oops!", "Well played!"]
const EMOJIS := ["GG", ":)", "Wow!", "Oops", "Nice!", "Ha!"]
const BOARD_POS := Vector2(10, 198)
const BOARD_SIZE := 700.0
const CELL := BOARD_SIZE / 15.0

const THEMES := {
	"Royal King": {
		"bg_center": Color(0.118, 0.294, 0.620), "bg_edge": Color(0.035, 0.094, 0.227),
		"bg_top": Color(0.118, 0.294, 0.620), "bg_bottom": Color(0.035, 0.094, 0.227),
		"board": Color(0.980, 0.965, 0.933), "cell": Color(0.980, 0.965, 0.933), "tile": Color(0.980, 0.965, 0.933),
		"line": Color(0.812, 0.769, 0.690), "tile_border": Color(0.812, 0.769, 0.690),
		"panel": Color(0.071, 0.153, 0.369, 0.92), "text": Color(1, 1, 1),
		"accent": Color(0.961, 0.769, 0.263), "rim": Color(0.949, 0.741, 0.259),
		"hud_bg": Color(0.051, 0.106, 0.259, 0.95),
		"frame_a": Color(0.949, 0.741, 0.259), "frame_b": Color(0.361, 0.157, 0.071),
		"frame_wood": Color(0.361, 0.157, 0.071), "frame_gold": Color(0.949, 0.741, 0.259),
		"particle": Color(0.961, 0.769, 0.263),
		"title_top": Color(1.000, 0.914, 0.659), "title_bottom": Color(0.949, 0.741, 0.259),
		"player_colors": [Color(0.902, 0.224, 0.275), Color(0.122, 0.659, 0.333), Color(0.957, 0.706, 0.102), Color(0.133, 0.545, 0.902)],
	},
	"Luxury Gold": {
		"bg_center": Color(0.051, 0.149, 0.141), "bg_edge": Color(0.020, 0.035, 0.055),
		"bg_top": Color(0.051, 0.149, 0.141), "bg_bottom": Color(0.020, 0.035, 0.055),
		"board": Color(0.957, 0.937, 0.894), "cell": Color(0.957, 0.937, 0.894), "tile": Color(0.957, 0.937, 0.894),
		"line": Color(0.780, 0.729, 0.620), "tile_border": Color(0.780, 0.729, 0.620),
		"panel": Color(0.063, 0.125, 0.110, 0.92), "text": Color(1, 1, 1),
		"accent": Color(0.910, 0.788, 0.478), "rim": Color(0.898, 0.773, 0.482),
		"hud_bg": Color(0.039, 0.075, 0.102, 0.95),
		"frame_a": Color(0.898, 0.773, 0.482), "frame_b": Color(0.239, 0.141, 0.086),
		"frame_wood": Color(0.239, 0.141, 0.086), "frame_gold": Color(0.898, 0.773, 0.482),
		"particle": Color(0.910, 0.788, 0.478),
		"title_top": Color(1.000, 0.914, 0.659), "title_bottom": Color(0.898, 0.773, 0.482),
		"player_colors": [Color(0.722, 0.145, 0.243), Color(0.082, 0.502, 0.322), Color(0.831, 0.608, 0.153), Color(0.114, 0.388, 0.722)],
	},
	"Syber Neon": {
		"bg_center": Color(0.071, 0.110, 0.239), "bg_edge": Color(0.020, 0.024, 0.051),
		"bg_top": Color(0.071, 0.110, 0.239), "bg_bottom": Color(0.020, 0.024, 0.051),
		"board": Color(0.918, 0.965, 1.000), "cell": Color(0.918, 0.965, 1.000), "tile": Color(0.918, 0.965, 1.000),
		"line": Color(0.549, 0.722, 0.839), "tile_border": Color(0.549, 0.722, 0.839),
		"panel": Color(0.051, 0.106, 0.259, 0.92), "text": Color(1, 1, 1),
		"accent": Color(0.133, 0.827, 0.933), "rim": Color(0.133, 0.827, 0.933),
		"hud_bg": Color(0.039, 0.078, 0.196, 0.95),
		"frame_a": Color(0.133, 0.827, 0.933), "frame_b": Color(0.067, 0.102, 0.212),
		"frame_wood": Color(0.067, 0.102, 0.212), "frame_gold": Color(0.133, 0.827, 0.933),
		"particle": Color(0.133, 0.827, 0.933),
		"title_top": Color(1.000, 0.914, 0.659), "title_bottom": Color(0.133, 0.827, 0.933),
		"player_colors": [Color(1.000, 0.180, 0.388), Color(0.000, 0.898, 0.608), Color(1.000, 0.820, 0.400), Color(0.000, 0.733, 0.976)],
	},
}

const TOKEN_STYLES := [
	{"id": "classic", "name": "Classic Glossy", "rarity": "COMMON", "price": 0, "currency": "coins", "card": Color(0.48, 0.32, 0.08)},
	{"id": "crystal", "name": "Crystal Jewel", "rarity": "RARE", "price": 1500, "currency": "coins", "card": Color(0.09, 0.24, 0.50)},
	{"id": "crown", "name": "Royal Crown", "rarity": "LEGENDARY", "price": 2500, "currency": "coins", "card": Color(0.28, 0.11, 0.38)},
	{"id": "neon", "name": "Neon Cyber", "rarity": "EPIC", "price": 50, "currency": "gems", "card": Color(0.12, 0.08, 0.32)},
]
const DICE_STYLES := [
	{"id": "ivory", "name": "Ivory Classic", "rarity": "COMMON", "price": 0, "currency": "coins", "card": Color(0.42, 0.32, 0.15)},
	{"id": "obsidian", "name": "Obsidian Gold", "rarity": "RARE", "price": 1200, "currency": "coins", "card": Color(0.10, 0.10, 0.14)},
	{"id": "neon", "name": "Neon Cube", "rarity": "EPIC", "price": 40, "currency": "gems", "card": Color(0.08, 0.14, 0.34)},
]
const SPIN_REWARDS := [50, 100, 150, 200, 300, 500]


class TitleTextView:
	extends Control
	var game = null

	func _ready() -> void:
		mouse_filter = Control.MOUSE_FILTER_IGNORE

	func _draw() -> void:
		if game:
			game.draw_title_text(self)


class SpinWheelView:
	extends Control
	var game = null

	func _ready() -> void:
		mouse_filter = Control.MOUSE_FILTER_IGNORE

	func _draw() -> void:
		if game:
			game.draw_spin_wheel(self)


class HudView:
	extends Control
	var game = null
	var seat := 0
	var _acc := 0.0

	func _ready() -> void:
		mouse_filter = Control.MOUSE_FILTER_IGNORE

	func _process(delta: float) -> void:
		if visible and game and seat == game.current_turn() and game.turn_timer_active:
			_acc += delta
			if _acc >= 0.05:
				_acc = 0.0
				queue_redraw()

	func _draw() -> void:
		if game:
			game.draw_hud(self, seat)


# --- settings / wallet ---
var player_name := "SYBER"
var server_url := "http://5.175.140.36:8765"
var theme_name := "Royal King"
var vibe_on := true
var sound_on := true
var music_on := true
var vibration_on := true
var coins := 1000
var gems := 10
var wins := 0
var equipped_token := "classic"
var equipped_dice := "ivory"
var owned_tokens: Array = ["classic"]
var owned_dice: Array = ["ivory"]
var last_daily_unix := 0
var last_spin_unix := 0
var shop_tab := "tokens"
var shop_grid: Control
var shop_coins_label: Label
var shop_gems_label: Label
var shop_tab_buttons := {}
var daily_button: Button
var spin_button: Button
var spin_overlay: Control
var spin_wheel_view: SpinWheelView
var spin_angle := 0.0
var game_coins_label: Label
var game_gems_label: Label
var game_sound_icon: TextureRect
var game_vibe_button: Button
var hud_views: Array = []
var bg_rect: ColorRect
var stage: Control
var _gloss_shader: Shader
var _redraw_acc := 0.0

# --- screens / widgets ---
var screens := {}
var current_screen := ""
var home_coins_label: Label
var home_gems_label: Label
var home_profile_label: Label
var setup_title: Label
var setup_rows: Array = []
var setup_count_buttons: Array = []
var settings_name_edit: LineEdit
var settings_url_edit: LineEdit
var settings_theme_label: Label
var settings_toggles := {}
var lobby_code_label: Label
var lobby_players_label: Label
var lobby_start_button: Button
var lobby_status_label: Label
var join_code_edit: LineEdit
var board: Ludo3D.Board3DView
var dice_view: Ludo3D.Dice3DView
var message_label: Label
var chips: Array = []
var chip_labels: Array = []
var chip_star_rows: Array = []
var bubble_labels: Array = []
var timer_bar: ColorRect
var roll_button: Button
var pause_overlay: Control
var chat_panel: Control
var chat_history: Label
var winner_overlay: Control
var winner_title: Label
var winner_subtitle: Label
var winner_rematch_button: Button
var toast_label: Label
var coming_soon_overlay: Control
var vibe_card: Panel
var vibe_card_label: Label
var vibe_tween: Tween
var setup_name_edits: Array = []
var custom_names := ["", "", "", ""]
var capture_particles: CPUParticles2D
var confetti_particles: CPUParticles2D
var floaters: Array = []

# --- audio ---
var sfx_players: Array = []
var music_player: AudioStreamPlayer
var sounds := {}

# --- game state ---
var engine = LudoRules.new()
var mode := "computer" # computer | local | online
var setup_mode := "computer"
var player_count := 4
var human_color := 0
var local_seat_human := [true, false, false, false]
var seat_ai := [false, true, true, true]
var seat_active := [true, true, true, true]
var seat_names := ["Red", "Green", "Yellow", "Blue"]
var profile_seat := 0
var display_tokens: Array = []
var token_pos: Array = []
var token_hop_y: Array = []
var token_scale: Array = []
var token_squash: Array = []
var animating := false
var paused_game := false
var game_id := 0
var reward_claimed := false
var turn_time_left := 15.0
var turn_timer_active := false
var shake := 0.0

# --- online state ---
var room_code := ""
var player_id := ""
var your_seat := -1
var online_state: Dictionary = {}
var online_started := false
var last_chat_id := 0
var chat_log: Array = []
var http: HTTPRequest
var http_busy := false
var http_queue: Array = []
var poll_timer: Timer
var rng := RandomNumberGenerator.new()


func theme() -> Dictionary:
	return THEMES[theme_name]


func pcolor(player: int) -> Color:
	return theme()["player_colors"][player]


func _build_bg() -> void:
	bg_rect = ColorRect.new()
	bg_rect.set_anchors_preset(Control.PRESET_FULL_RECT)
	bg_rect.mouse_filter = Control.MOUSE_FILTER_IGNORE
	bg_rect.z_index = -10
	var mat := ShaderMaterial.new()
	var shader = load("res://assets/shaders/royal_bg.gdshader")
	if shader:
		mat.shader = shader
		bg_rect.material = mat
	add_child(bg_rect)
	_update_bg_uniforms()


func _update_bg_uniforms() -> void:
	if bg_rect == null or bg_rect.material == null:
		return
	var th := theme()
	var mat: ShaderMaterial = bg_rect.material
	mat.set_shader_parameter("center_color", th["bg_center"])
	mat.set_shader_parameter("edge_color", th["bg_edge"])
	mat.set_shader_parameter("accent_color", th["accent"])


func _layout_stage() -> void:
	if stage == null:
		return
	var view := get_viewport_rect().size
	if view.x < 10.0 or view.y < 10.0:
		view = Vector2(720, 1280)
	var sc := minf(view.x / 720.0, view.y / 1280.0)
	stage.scale = Vector2(sc, sc)
	stage.position = (view - Vector2(720.0, 1280.0) * sc) * 0.5


func _ready() -> void:
	rng.randomize()
	load_settings()
	if ResourceLoader.exists("res://assets/shaders/glossy_panel.gdshader"):
		_gloss_shader = load("res://assets/shaders/glossy_panel.gdshader")
	for p in range(4):
		var row: Array = []
		var prow: Array = []
		var hrow: Array = []
		var srow: Array = []
		var qrow: Array = []
		for t in range(4):
			row.append(-1)
			prow.append(Vector2.ZERO)
			hrow.append(0.0)
			srow.append(1.0)
			qrow.append(Vector2.ONE)
		display_tokens.append(row)
		token_pos.append(prow)
		token_hop_y.append(hrow)
		token_scale.append(srow)
		token_squash.append(qrow)
	_load_sounds()
	_make_floaters()
	_build_bg()

	stage = Control.new()
	stage.size = Vector2(720, 1280)
	stage.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(stage)
	resized.connect(_layout_stage)
	_layout_stage()

	_build_screens()
	http = HTTPRequest.new()
	http.timeout = 15.0
	add_child(http)
	http.request_completed.connect(_on_http_completed)
	poll_timer = Timer.new()
	poll_timer.wait_time = 1.0
	poll_timer.timeout.connect(_on_poll_timeout)
	add_child(poll_timer)
	show_screen("home")
	_update_home()
	_play_music()
	if vibe_on:
		get_tree().create_timer(0.7).timeout.connect(func() -> void: vibe_toast("Ajao yaar, aaj board pe raaj karte hain!"))


func _process(delta: float) -> void:
	for f in floaters:
		f["pos"].y -= f["speed"] * delta
		f["pos"].x += sin(Time.get_ticks_msec() / 900.0 + f["rot"] * 6.0) * 8.0 * delta
		f["rot"] += delta * 0.4
		if f["pos"].y < -60:
			f["pos"].y = size.y + 60
			f["pos"].x = rng.randf_range(10, maxf(size.x - 10.0, 710.0))
	_redraw_acc += delta
	if _redraw_acc >= 0.05:
		_redraw_acc = 0.0
		queue_redraw()
	if shake > 0.0:
		shake = max(0.0, shake - delta * 30.0)
		if board:
			board.position = BOARD_POS + Vector2(rng.randf_range(-shake, shake), rng.randf_range(-shake, shake))
	elif board and board.position != BOARD_POS:
		board.position = BOARD_POS
	if turn_timer_active and not paused_game and current_screen == "game":
		turn_time_left -= delta
		if turn_time_left <= 0.0:
			turn_timer_active = false
			_on_turn_timeout()


func _draw() -> void:
	var th := theme()
	var pcol: Color = th["particle"]
	for f in floaters:
		var pos: Vector2 = f["pos"]
		var twinkle := 0.5 + 0.5 * sin(Time.get_ticks_msec() / 700.0 + f["rot"] * 9.0)
		var bc := pcol
		bc.a = 0.09 + twinkle * 0.14
		draw_circle(pos, f["radius"] * 2.1, Color(bc, bc.a * 0.35))
		draw_circle(pos, f["radius"], bc)
		draw_circle(pos, f["radius"] * 0.42, Color(1, 1, 1, 0.18 + twinkle * 0.18))


func _make_floaters() -> void:
	for i in range(22):
		floaters.append({
			"pos": Vector2(rng.randf_range(10, 710), rng.randf_range(0, 1280)),
			"speed": rng.randf_range(16, 44),
			"rot": rng.randf_range(0, TAU),
			"radius": rng.randf_range(3.0, 8.5),
		})


# ------------------------------------------------------------------ settings

func load_settings() -> void:
	var cfg := ConfigFile.new()
	if cfg.load("user://save.cfg") == OK:
		player_name = str(cfg.get_value("profile", "name", player_name))
		server_url = str(cfg.get_value("online", "server_url", server_url))
		theme_name = str(cfg.get_value("ui", "theme", theme_name))
		var legacy := {"Classic": "Royal King", "Royal Night": "Royal King", "Candy": "Luxury Gold"}
		if legacy.has(theme_name):
			theme_name = legacy[theme_name]
		if not THEMES.has(theme_name):
			theme_name = "Royal King"
		vibe_on = bool(cfg.get_value("ui", "vibe", true))
		sound_on = bool(cfg.get_value("ui", "sound", true))
		music_on = bool(cfg.get_value("ui", "music", true))
		vibration_on = bool(cfg.get_value("ui", "vibration", true))
		coins = int(cfg.get_value("wallet", "coins", 1000))
		gems = int(cfg.get_value("wallet", "gems", 10))
		wins = int(cfg.get_value("wallet", "wins", 0))
		equipped_token = str(cfg.get_value("shop", "equipped_token", "classic"))
		equipped_dice = str(cfg.get_value("shop", "equipped_dice", "ivory"))
		owned_tokens = str(cfg.get_value("shop", "owned_tokens", "classic")).split(",", false)
		owned_dice = str(cfg.get_value("shop", "owned_dice", "ivory")).split(",", false)
		if not owned_tokens.has("classic"):
			owned_tokens.append("classic")
		if not owned_dice.has("ivory"):
			owned_dice.append("ivory")
		last_daily_unix = int(cfg.get_value("bonus", "last_daily", 0))
		last_spin_unix = int(cfg.get_value("bonus", "last_spin", 0))


func save_settings() -> void:
	var cfg := ConfigFile.new()
	cfg.set_value("profile", "name", player_name)
	cfg.set_value("online", "server_url", server_url)
	cfg.set_value("ui", "theme", theme_name)
	cfg.set_value("ui", "vibe", vibe_on)
	cfg.set_value("ui", "sound", sound_on)
	cfg.set_value("ui", "music", music_on)
	cfg.set_value("ui", "vibration", vibration_on)
	cfg.set_value("wallet", "coins", coins)
	cfg.set_value("wallet", "gems", gems)
	cfg.set_value("wallet", "wins", wins)
	cfg.set_value("shop", "equipped_token", equipped_token)
	cfg.set_value("shop", "equipped_dice", equipped_dice)
	cfg.set_value("shop", "owned_tokens", ",".join(PackedStringArray(owned_tokens)))
	cfg.set_value("shop", "owned_dice", ",".join(PackedStringArray(owned_dice)))
	cfg.set_value("bonus", "last_daily", last_daily_unix)
	cfg.set_value("bonus", "last_spin", last_spin_unix)
	cfg.save("user://save.cfg")


# --------------------------------------------------------------------- audio

func _load_sounds() -> void:
	for name in ["click", "dice", "hop", "capture", "chat", "win", "lose", "turn"]:
		var stream = load("res://assets/sounds/" + name + ".wav")
		if stream:
			sounds[name] = stream
	for i in range(6):
		var p := AudioStreamPlayer.new()
		add_child(p)
		sfx_players.append(p)
	music_player = AudioStreamPlayer.new()
	add_child(music_player)
	var music = load("res://assets/sounds/music.wav")
	if music is AudioStreamWAV:
		music.loop_mode = AudioStreamWAV.LOOP_FORWARD
		music.loop_begin = 0
		music.loop_end = int(music.get_length() * music.mix_rate)
		music_player.stream = music
		music_player.volume_db = -16.0


func play_sound(name: String) -> void:
	if not sound_on or not sounds.has(name):
		return
	for p in sfx_players:
		if not p.playing:
			p.stream = sounds[name]
			p.play()
			return


func _play_music() -> void:
	if music_on and current_screen in ["home", "setup", "settings", "help", "lobby", "shop"]:
		if not music_player.playing:
			music_player.play()
	else:
		music_player.stop()


func vibrate(ms: int) -> void:
	if vibration_on:
		Input.vibrate_handheld(ms)


# -------------------------------------------------------------- UI factories

func make_tex_icon(parent: Control, icon_name: String, pos: Vector2, sz: Vector2) -> TextureRect:
	var tr := TextureRect.new()
	tr.position = pos
	tr.size = sz
	tr.mouse_filter = Control.MOUSE_FILTER_IGNORE
	tr.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	tr.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	tr.texture_filter = CanvasItem.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS
	tr.texture = Ludo3D.load_tex("res://assets/ui/" + icon_name + ".png")
	parent.add_child(tr)
	return tr


func make_label(parent: Control, text: String, pos: Vector2, font_sz: int, color: Color, align := HORIZONTAL_ALIGNMENT_CENTER, width := 680.0) -> Label:
	var l := Label.new()
	l.text = text
	l.position = pos
	l.size = Vector2(width, font_sz * 1.5)
	l.horizontal_alignment = align
	l.add_theme_font_size_override("font_size", font_sz)
	l.add_theme_color_override("font_color", color)
	l.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.50))
	l.add_theme_constant_override("shadow_offset_x", 2)
	l.add_theme_constant_override("shadow_offset_y", 2)
	parent.add_child(l)
	return l


func style_box(color: Color, radius: int, border := Color(0, 0, 0, 0), border_w := 0) -> StyleBoxFlat:
	var s := StyleBoxFlat.new()
	s.bg_color = color
	s.corner_radius_top_left = radius
	s.corner_radius_top_right = radius
	s.corner_radius_bottom_left = radius
	s.corner_radius_bottom_right = radius
	if border_w > 0:
		s.border_color = border
		s.border_width_left = border_w
		s.border_width_right = border_w
		s.border_width_top = border_w
		s.border_width_bottom = border_w
	s.shadow_color = Color(0, 0, 0, 0.35)
	s.shadow_size = 6
	s.shadow_offset = Vector2(0, 3)
	return s


func style_box_3d(color: Color, radius: int, rim: Color) -> StyleBoxFlat:
	var sb := StyleBoxFlat.new()
	sb.bg_color = color
	sb.corner_radius_top_left = radius
	sb.corner_radius_top_right = radius
	sb.corner_radius_bottom_left = radius
	sb.corner_radius_bottom_right = radius
	sb.border_color = rim
	sb.border_width_left = 2
	sb.border_width_right = 2
	sb.border_width_top = 2
	sb.border_width_bottom = 2
	sb.shadow_color = color.darkened(0.55)
	sb.shadow_size = 2
	sb.shadow_offset = Vector2(0, 7)
	return sb


func _add_gloss_overlay(ctrl: Control, sz: Vector2, radius := 18) -> void:
	var gloss := Panel.new()
	gloss.mouse_filter = Control.MOUSE_FILTER_IGNORE
	gloss.position = Vector2(4, 3)
	gloss.size = Vector2(sz.x - 8, sz.y - 6)
	var sb := StyleBoxFlat.new()
	sb.bg_color = Color(1, 1, 1, 0.16)
	sb.corner_radius_top_left = radius
	sb.corner_radius_top_right = radius
	sb.corner_radius_bottom_left = radius
	sb.corner_radius_bottom_right = radius
	gloss.add_theme_stylebox_override("panel", sb)
	if _gloss_shader:
		var mat := ShaderMaterial.new()
		mat.shader = _gloss_shader
		gloss.material = mat
	ctrl.add_child(gloss)


func make_button(parent: Control, text: String, pos: Vector2, sz: Vector2, color: Color, callback: Callable, font_size := 34, burst := false) -> Button:
	var b := Button.new()
	b.text = text
	b.position = pos
	b.size = sz
	b.pivot_offset = sz / 2.0
	b.set_meta("home_y", pos.y)
	var rim: Color = theme()["rim"]
	b.add_theme_font_size_override("font_size", font_size)
	b.add_theme_color_override("font_color", Color.WHITE)
	b.add_theme_color_override("font_hover_color", Color.WHITE)
	b.add_theme_color_override("font_pressed_color", Color.WHITE)
	b.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.60))
	b.add_theme_constant_override("shadow_offset_x", 0)
	b.add_theme_constant_override("shadow_offset_y", 2)
	b.add_theme_stylebox_override("normal", style_box_3d(color, 20, rim))
	b.add_theme_stylebox_override("hover", style_box_3d(color.lightened(0.10), 20, rim.lightened(0.25)))
	var pressed_sb := style_box_3d(color.darkened(0.12), 20, rim)
	pressed_sb.shadow_offset = Vector2(0, 2)
	b.add_theme_stylebox_override("pressed", pressed_sb)
	b.add_theme_stylebox_override("disabled", style_box_3d(color.darkened(0.25), 20, rim.darkened(0.3)))
	b.add_theme_stylebox_override("focus", style_box(Color(0, 0, 0, 0), 20))
	_add_gloss_overlay(b, sz, 18)
	b.pressed.connect(func() -> void:
		play_sound("click")
		if burst:
			_press_burst(b)
		callback.call()
	)
	b.button_down.connect(func() -> void:
		var tw := create_tween()
		tw.set_parallel(true)
		tw.tween_property(b, "position:y", float(b.get_meta("home_y")) + 5.0, 0.07)
		tw.tween_property(b, "scale", Vector2(0.985, 0.97), 0.07)
	)
	b.button_up.connect(func() -> void:
		var tw := create_tween()
		tw.set_parallel(true)
		tw.tween_property(b, "position:y", float(b.get_meta("home_y")), 0.14).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
		tw.tween_property(b, "scale", Vector2.ONE, 0.14).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	)
	parent.add_child(b)
	return b


func _press_burst(b: Button) -> void:
	var p := CPUParticles2D.new()
	p.amount = 16
	p.lifetime = 0.55
	p.one_shot = true
	p.explosiveness = 0.95
	p.direction = Vector2(0, -1)
	p.spread = 180.0
	p.gravity = Vector2(0, 320)
	p.initial_velocity_min = 90.0
	p.initial_velocity_max = 240.0
	p.scale_amount_min = 2.5
	p.scale_amount_max = 5.0
	p.color = theme()["particle"]
	p.z_index = 80
	var local_center := (b.global_position - stage.position) / maxf(stage.scale.x, 0.01) + b.size / 2.0
	p.position = local_center
	stage.add_child(p)
	p.restart()
	get_tree().create_timer(0.8).timeout.connect(p.queue_free)


func make_hud_pill(parent: Control, pos: Vector2, sz: Vector2) -> Panel:
	var th := theme()
	var pill := Panel.new()
	pill.position = pos
	pill.size = sz
	var sb := style_box_3d(th["hud_bg"], int(sz.y / 2.0), th["rim"])
	sb.shadow_offset = Vector2(0, 4)
	pill.add_theme_stylebox_override("panel", sb)
	parent.add_child(pill)
	var hi := Panel.new()
	hi.mouse_filter = Control.MOUSE_FILTER_IGNORE
	hi.position = Vector2(10, 3)
	hi.size = Vector2(sz.x - 20, sz.y * 0.34)
	var hi_sb := StyleBoxFlat.new()
	hi_sb.bg_color = Color(1, 1, 1, 0.14)
	hi_sb.corner_radius_top_left = int(sz.y / 2.0)
	hi_sb.corner_radius_top_right = int(sz.y / 2.0)
	hi_sb.corner_radius_bottom_left = 24
	hi_sb.corner_radius_bottom_right = 24
	hi.add_theme_stylebox_override("panel", hi_sb)
	pill.add_child(hi)
	return pill


func make_panel(parent: Control, pos: Vector2, sz: Vector2, color: Color, radius := 24) -> Panel:
	var p := Panel.new()
	p.position = pos
	p.size = sz
	p.add_theme_stylebox_override("panel", style_box(color, radius, Color(1, 1, 1, 0.35), 2))
	parent.add_child(p)
	return p


func make_edit(parent: Control, text: String, pos: Vector2, sz: Vector2, placeholder: String) -> LineEdit:
	var e := LineEdit.new()
	e.text = text
	e.placeholder_text = placeholder
	e.position = pos
	e.size = sz
	e.add_theme_font_size_override("font_size", 30)
	var sb_n := style_box(Color(1, 1, 1, 0.92), 16)
	sb_n.content_margin_left = 18
	var sb_f := style_box(Color.WHITE, 16, theme()["accent"], 3)
	sb_f.content_margin_left = 18
	e.add_theme_stylebox_override("normal", sb_n)
	e.add_theme_stylebox_override("focus", sb_f)
	e.add_theme_color_override("font_color", Color(0.12, 0.12, 0.2))
	parent.add_child(e)
	return e


func new_screen(name: String) -> Control:
	var c := Control.new()
	c.position = Vector2.ZERO
	c.size = Vector2(720, 1280)
	c.visible = false
	stage.add_child(c)
	screens[name] = c
	return c


func show_screen(name: String) -> void:
	for key in screens:
		screens[key].visible = key == name
	current_screen = name
	var c: Control = screens[name]
	c.modulate = Color(1, 1, 1, 0)
	c.position.x = 36
	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(c, "modulate:a", 1.0, 0.25)
	tw.tween_property(c, "position:x", 0.0, 0.25).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)
	queue_redraw()
	_play_music()


func toast(text: String) -> void:
	if toast_label == null:
		toast_label = make_label(stage, "", Vector2(60, 1170), 28, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 600)
		toast_label.z_index = 100
	toast_label.text = text
	toast_label.modulate.a = 1.0
	var tw := create_tween()
	tw.tween_interval(2.2)
	tw.tween_property(toast_label, "modulate:a", 0.0, 0.5)


# ------------------------------------------------------------- title / vibe

func draw_title_text(tv: Control) -> void:
	var th := theme()
	var font := ThemeDB.fallback_font
	var cx := tv.size.x / 2.0
	_draw_extruded_text(tv, font, "SYBER", Vector2(cx, 82), 84, th["title_top"], th["title_bottom"])
	_draw_extruded_text(tv, font, "LUDO", Vector2(cx, 174), 108, Color.WHITE, Color(0.42, 0.48, 0.60))
	var sub := "3D ROYALE EDITION"
	var sub_w := font.get_string_size(sub, HORIZONTAL_ALIGNMENT_LEFT, -1, 24).x
	tv.draw_string(font, Vector2(cx - sub_w / 2.0, 208), sub, HORIZONTAL_ALIGNMENT_LEFT, -1, 24, th["accent"])


func _draw_extruded_text(tv: Control, font: Font, text: String, center_baseline: Vector2, font_size: int, top_col: Color, bottom_col: Color) -> void:
	var w := font.get_string_size(text, HORIZONTAL_ALIGNMENT_LEFT, -1, font_size).x
	var x := center_baseline.x - w / 2.0
	for i in range(8, 0, -1):
		tv.draw_string(font, Vector2(x, center_baseline.y + i * 1.6), text, HORIZONTAL_ALIGNMENT_LEFT, -1, font_size, Color(0.04, 0.03, 0.10, 0.92))
	for i in range(5, -1, -1):
		var c := bottom_col.lerp(top_col, 1.0 - float(i) / 5.0)
		tv.draw_string(font, Vector2(x, center_baseline.y - i * 1.1), text, HORIZONTAL_ALIGNMENT_LEFT, -1, font_size, c)
	tv.draw_string(font, Vector2(x, center_baseline.y - 6.5), text, HORIZONTAL_ALIGNMENT_LEFT, -1, font_size, Color(top_col, 0.55))


func _build_vibe_card() -> void:
	vibe_card = Panel.new()
	vibe_card.position = Vector2(60, 108)
	vibe_card.size = Vector2(600, 82)
	vibe_card.z_index = 120
	vibe_card.visible = false
	var sb := style_box_3d(Color(0.08, 0.06, 0.22, 0.96), 20, theme()["rim"])
	sb.shadow_offset = Vector2(0, 5)
	vibe_card.add_theme_stylebox_override("panel", sb)
	stage.add_child(vibe_card)
	make_tex_icon(vibe_card, "crown", Vector2(14, 13), Vector2(56, 56))
	vibe_card_label = make_label(vibe_card, "", Vector2(82, 12), 26, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 500)
	vibe_card_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	vibe_card_label.size = Vector2(500, 60)


func vibe_toast(msg: String) -> void:
	if not vibe_on:
		if vibe_tween and vibe_tween.is_valid():
			vibe_tween.kill()
		if vibe_card != null:
			vibe_card.visible = false
		return
	if vibe_card == null:
		_build_vibe_card()
	vibe_card_label.text = msg
	vibe_card.visible = true
	if vibe_tween and vibe_tween.is_valid():
		vibe_tween.kill()
	# Never block gameplay corner HUDs or dice tray when on game screen.
	var target_y := 994.0 if current_screen == "game" else 108.0
	vibe_card.position = Vector2(60, target_y - 16.0)
	vibe_card.modulate.a = 0.0
	vibe_tween = create_tween()
	vibe_tween.tween_property(vibe_card, "position:y", target_y, 0.28).set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	vibe_tween.parallel().tween_property(vibe_card, "modulate:a", 1.0, 0.22)
	vibe_tween.tween_interval(2.5)
	vibe_tween.tween_property(vibe_card, "modulate:a", 0.0, 0.42)
	vibe_tween.tween_callback(func() -> void: vibe_card.visible = false)


func apply_ui_theme(name: String, go_home := true) -> void:
	if not THEMES.has(name):
		return
	theme_name = name
	save_settings()
	_update_bg_uniforms()
	_rebuild_all()
	if go_home:
		show_screen("home")
		vibe_toast(name + " theme lag gaya!")
	elif current_screen == "game":
		snap_tokens()
		update_chips()
		refresh_roll_button()


# ------------------------------------------------------------------- screens

func _build_screens() -> void:
	_build_home()
	_build_shop()
	_build_spin_overlay()
	_build_coming_soon_overlay()
	_build_setup()
	_build_settings()
	_build_help()
	_build_lobby()
	_build_game()


func _build_coming_soon_overlay() -> void:
	coming_soon_overlay = Control.new()
	coming_soon_overlay.position = Vector2.ZERO
	coming_soon_overlay.size = Vector2(720, 1280)
	coming_soon_overlay.visible = false
	coming_soon_overlay.z_index = 90
	stage.add_child(coming_soon_overlay)
	var dim := ColorRect.new()
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	dim.color = Color(0, 0, 0, 0.62)
	coming_soon_overlay.add_child(dim)
	make_panel(coming_soon_overlay, Vector2(80, 420), Vector2(560, 410), Color(0.14, 0.12, 0.32, 0.98), 30)
	make_tex_icon(coming_soon_overlay, "lock", Vector2(315, 444), Vector2(90, 90))
	make_label(coming_soon_overlay, "Coming Soon", Vector2(80, 545), 50, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 560)
	make_label(coming_soon_overlay, "Offline Mode Active\nVS Computer aur Local khelein!", Vector2(80, 618), 30, Color(1, 1, 1, 0.85), HORIZONTAL_ALIGNMENT_CENTER, 560)
	make_button(coming_soon_overlay, "OK", Vector2(220, 725), Vector2(280, 80), Color(0.20, 0.78, 0.45), func() -> void: coming_soon_overlay.visible = false, 36)


func show_coming_soon() -> void:
	if coming_soon_overlay:
		coming_soon_overlay.visible = true
		coming_soon_overlay.modulate.a = 0.0
		var tw := create_tween()
		tw.tween_property(coming_soon_overlay, "modulate:a", 1.0, 0.22)
	toast("Coming Soon — Offline Mode Active")


func _build_home() -> void:
	var s := new_screen("home")
	var th := theme()

	# Top HUD: Avatar + Name/Lv, Coins, Gems, Settings, Rules.
	make_hud_pill(s, Vector2(16, 20), Vector2(230, 72))
	make_tex_icon(s, "avatar_0", Vector2(24, 26), Vector2(60, 60))
	home_profile_label = make_label(s, "", Vector2(90, 38), 23, th["text"], HORIZONTAL_ALIGNMENT_LEFT, 150)

	make_hud_pill(s, Vector2(254, 20), Vector2(150, 72))
	make_tex_icon(s, "coin", Vector2(262, 32), Vector2(48, 48))
	home_coins_label = make_label(s, "", Vector2(312, 37), 28, th["accent"], HORIZONTAL_ALIGNMENT_LEFT, 88)

	make_hud_pill(s, Vector2(412, 20), Vector2(134, 72))
	make_tex_icon(s, "gem", Vector2(420, 32), Vector2(48, 48))
	home_gems_label = make_label(s, "", Vector2(470, 37), 28, Color(0.55, 0.9, 1.0), HORIZONTAL_ALIGNMENT_LEFT, 72)

	var gear_btn := make_button(s, "", Vector2(556, 20), Vector2(70, 70), Color(0.14, 0.20, 0.40),
		func() -> void: open_settings(), 24, true)
	make_tex_icon(gear_btn, "settings", Vector2(11, 11), Vector2(48, 48))
	var rules_btn := make_button(s, "", Vector2(634, 20), Vector2(70, 70), Color(0.14, 0.20, 0.40),
		func() -> void: show_screen("help"), 24, true)
	make_tex_icon(rules_btn, "rules", Vector2(11, 11), Vector2(48, 48))

	# Live 3D Crown + Pawns + Dice showcase behind extruded SYBER LUDO logo.
	var hero3d := Ludo3D.Hero3DView.new()
	hero3d.game = self
	hero3d.position = Vector2(20, 90)
	hero3d.size = Vector2(680, 300)
	s.add_child(hero3d)

	var title := TitleTextView.new()
	title.game = self
	title.position = Vector2(20, 198)
	title.size = Vector2(680, 212)
	s.add_child(title)

	var off_pill := make_hud_pill(s, Vector2(230, 404), Vector2(260, 44))
	make_label(off_pill, "OFFLINE MODE ACTIVE", Vector2(0, 7), 21, Color(0.45, 1.0, 0.62), HORIZONTAL_ALIGNMENT_CENTER, 260)

	# 2x2 Glossy Mode Cards.
	var cards := [
		["VS COMPUTER", "bot", Color(0.46, 0.20, 0.78), "Ajao yaar, Bot ko aaj board pe hara dete hain!", func() -> void: open_setup("computer"), false],
		["PASS N PLAY", "board", Color(0.92, 0.52, 0.06), "Doston ke sath Pass & Play ka maza hi alag hai!", func() -> void: open_setup("local"), false],
		["ONLINE", "globe", Color(0.06, 0.44, 0.84), "Online jald aa raha hai, abhi offline raaj karo!", func() -> void: show_coming_soon(), true],
		["PRIVATE / JOIN", "friends", Color(0.06, 0.58, 0.34), "Private room jald khulega, squad tayyar rakho!", func() -> void: show_coming_soon(), true],
	]
	for i in range(4):
		var card: Array = cards[i]
		var pos := Vector2(36 + (i % 2) * 336, 464 + (i / 2) * 212)
		var vibe_line: String = card[3]
		var action: Callable = card[4]
		var btn := make_button(s, "", pos, Vector2(320, 194), card[2], func() -> void:
			vibe_toast(vibe_line)
			action.call()
		, 32, true)
		make_tex_icon(btn, str(card[1]), Vector2(114, 16), Vector2(92, 92))
		make_label(btn, str(card[0]), Vector2(8, 122), 30, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 304)
		if card[5]:
			var badge := make_panel(btn, Vector2(174, 10), Vector2(136, 34), Color(0.08, 0.10, 0.24, 0.88), 14)
			badge.mouse_filter = Control.MOUSE_FILTER_IGNORE
			make_tex_icon(badge, "lock", Vector2(8, 5), Vector2(24, 24))
			make_label(badge, "SOON", Vector2(34, 4), 19, Color(1, 0.88, 0.35), HORIZONTAL_ALIGNMENT_LEFT, 96)

	# Daily Bonus + Spin Wheel row.
	daily_button = make_button(s, "", Vector2(36, 902), Vector2(320, 92), Color(0.05, 0.52, 0.72),
		func() -> void: claim_daily_bonus(), 25, true)
	make_tex_icon(daily_button, "gift", Vector2(14, 14), Vector2(64, 64))
	var d_lbl := make_label(daily_button, "", Vector2(86, 12), 23, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 224)
	d_lbl.size = Vector2(224, 68)
	daily_button.set_meta("lbl", d_lbl)

	spin_button = make_button(s, "", Vector2(372, 902), Vector2(320, 92), Color(0.64, 0.16, 0.70),
		func() -> void: spin_wheel(), 25, true)
	make_tex_icon(spin_button, "wheel", Vector2(14, 14), Vector2(64, 64))
	var s_lbl := make_label(spin_button, "", Vector2(86, 12), 23, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 224)
	s_lbl.size = Vector2(224, 68)
	spin_button.set_meta("lbl", s_lbl)

	make_label(s, "3D Ludo Royale Edition • v4.0 • Offline", Vector2(20, 1016), 22, Color(1, 1, 1, 0.65))
	_build_dock(s, "HOME")


func _build_dock(parent: Control, active_tab: String) -> void:
	var dock := make_panel(parent, Vector2(0, 1162), Vector2(720, 118), Color(0.04, 0.08, 0.22, 0.97), 0)
	var tabs := [
		["SHOP", "shop", func() -> void: open_shop("tokens")],
		["THEMES", "themes", func() -> void: open_shop("themes")],
		["HOME", "home", func() -> void: show_screen("home")],
		["RULES", "rules", func() -> void: show_screen("help")],
		["SETTINGS", "settings", func() -> void: open_settings()],
	]
	for i in range(5):
		var tab: Array = tabs[i]
		var is_active: bool = str(tab[0]) == active_tab
		var action: Callable = tab[2]
		var btn := make_button(dock, "", Vector2(i * 144 + 4, 8), Vector2(136, 102),
			Color(0.84, 0.56, 0.08) if is_active else Color(0.10, 0.16, 0.36),
			func() -> void: action.call(), 20)
		if is_active:
			# Dark high-contrast circle backing so icons stay crisp on gold active tab.
			var bg := make_panel(btn, Vector2(40, 6), Vector2(56, 56), Color(0.07, 0.10, 0.24, 0.85), 28)
			bg.mouse_filter = Control.MOUSE_FILTER_IGNORE
		make_tex_icon(btn, str(tab[1]), Vector2(44, 10), Vector2(48, 48))
		make_label(btn, str(tab[0]), Vector2(4, 64), 20, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 128)


func _cooldown_text(last_unix: int) -> String:
	var remain := 86400 - (int(Time.get_unix_time_from_system()) - last_unix)
	if remain <= 0:
		return ""
	return "%dh %dm" % [remain / 3600, (remain % 3600) / 60]


func claim_daily_bonus() -> void:
	var wait := _cooldown_text(last_daily_unix)
	if wait != "":
		toast("Daily Bonus dobara " + wait + " mein milega")
		return
	last_daily_unix = int(Time.get_unix_time_from_system())
	coins += 100
	save_settings()
	_update_home()
	play_sound("win")
	vibe_toast("Daily Bonus mil gaya, +100 coins!")
	toast("+100 coins")


func spin_wheel() -> void:
	var wait := _cooldown_text(last_spin_unix)
	if wait != "":
		toast("Free spin dobara " + wait + " mein milega")
		return
	last_spin_unix = int(Time.get_unix_time_from_system())
	save_settings()
	_update_home()
	spin_overlay.visible = true
	play_sound("dice")
	var reward: int = SPIN_REWARDS[rng.randi_range(0, SPIN_REWARDS.size() - 1)]
	var target := spin_angle + TAU * 5.0 + rng.randf_range(0.0, TAU)
	var tw := create_tween()
	tw.tween_method(func(v: float) -> void:
		spin_angle = v
		if spin_wheel_view:
			spin_wheel_view.queue_redraw()
	, spin_angle, target, 2.4).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)
	tw.tween_callback(func() -> void:
		coins += reward
		save_settings()
		_update_home()
		play_sound("win")
		vibe_toast("Spin se +%d coins jeet liye!" % reward)
		toast("+%d coins" % reward)
	)


func draw_spin_wheel(c: Control) -> void:
	var th := theme()
	var gold: Color = th["frame_gold"]
	var ctr := c.size / 2.0
	var r := minf(c.size.x, c.size.y) * 0.44
	var cols := [Color(0.90, 0.22, 0.27), Color(0.96, 0.62, 0.04), Color(0.95, 0.85, 0.15),
		Color(0.18, 0.80, 0.44), Color(0.13, 0.83, 0.93), Color(0.58, 0.20, 0.92)]
	for i in range(6):
		var a0 := spin_angle + i * TAU / 6.0
		var pts := PackedVector2Array([ctr])
		for j in range(13):
			var a := a0 + j * (TAU / 6.0) / 12.0
			pts.append(ctr + Vector2(cos(a), sin(a)) * r)
		c.draw_colored_polygon(pts, cols[i])
	c.draw_arc(ctr, r, 0, TAU, 64, gold, 8.0)
	c.draw_circle(ctr, r * 0.26, gold)
	c.draw_circle(ctr, r * 0.14, Color.WHITE)
	c.draw_colored_polygon(PackedVector2Array([ctr + Vector2(-18, -r - 18),
		ctr + Vector2(18, -r - 18), ctr + Vector2(0, -r + 16)]), Color(0.90, 0.16, 0.28))


func _build_spin_overlay() -> void:
	spin_overlay = Control.new()
	spin_overlay.position = Vector2.ZERO
	spin_overlay.size = Vector2(720, 1280)
	spin_overlay.visible = false
	spin_overlay.z_index = 95
	stage.add_child(spin_overlay)
	var dim := ColorRect.new()
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	dim.color = Color(0, 0, 0, 0.66)
	spin_overlay.add_child(dim)
	make_panel(spin_overlay, Vector2(90, 300), Vector2(540, 620), Color(0.13, 0.10, 0.34, 0.98), 32)
	make_label(spin_overlay, "SPIN WHEEL", Vector2(90, 330), 48, Color(1, 0.88, 0.35), HORIZONTAL_ALIGNMENT_CENTER, 540)
	spin_wheel_view = SpinWheelView.new()
	spin_wheel_view.game = self
	spin_wheel_view.position = Vector2(160, 405)
	spin_wheel_view.size = Vector2(400, 400)
	spin_overlay.add_child(spin_wheel_view)
	make_button(spin_overlay, "Collect", Vector2(210, 820), Vector2(300, 80), Color(0.20, 0.78, 0.45),
		func() -> void: spin_overlay.visible = false, 36)


func _update_home() -> void:
	var level := 1 + wins / 3
	if home_profile_label:
		home_profile_label.text = "%s Lv.%d" % [player_name, level]
	if home_coins_label:
		home_coins_label.text = str(coins)
	if home_gems_label:
		home_gems_label.text = str(gems)
	if shop_coins_label:
		shop_coins_label.text = str(coins)
	if shop_gems_label:
		shop_gems_label.text = str(gems)
	if daily_button and daily_button.has_meta("lbl"):
		var wait := _cooldown_text(last_daily_unix)
		(daily_button.get_meta("lbl") as Label).text = "DAILY BONUS\n" + ("+100 coins" if wait == "" else "Wait " + wait)
	if spin_button and spin_button.has_meta("lbl"):
		var wait2 := _cooldown_text(last_spin_unix)
		(spin_button.get_meta("lbl") as Label).text = "SPIN WHEEL\n" + ("Free spin" if wait2 == "" else "Wait " + wait2)
	if game_coins_label:
		game_coins_label.text = str(coins)
	if game_gems_label:
		game_gems_label.text = str(gems)


# --------------------------------------------------------------------- shop

func _build_shop() -> void:
	var s := new_screen("shop")
	var th := theme()
	var back := make_button(s, "", Vector2(16, 20), Vector2(70, 70), Color(0.14, 0.20, 0.40),
		func() -> void: show_screen("home"), 32, true)
	make_tex_icon(back, "back", Vector2(13, 13), Vector2(44, 44))
	make_label(s, "ROYAL SHOP", Vector2(94, 24), 44, th["accent"], HORIZONTAL_ALIGNMENT_LEFT, 310)

	make_hud_pill(s, Vector2(408, 20), Vector2(154, 70))
	make_tex_icon(s, "coin", Vector2(416, 31), Vector2(46, 46))
	shop_coins_label = make_label(s, str(coins), Vector2(466, 36), 27, th["accent"], HORIZONTAL_ALIGNMENT_LEFT, 90)

	make_hud_pill(s, Vector2(570, 20), Vector2(134, 70))
	make_tex_icon(s, "gem", Vector2(578, 31), Vector2(46, 46))
	shop_gems_label = make_label(s, str(gems), Vector2(626, 36), 27, Color(0.55, 0.9, 1.0), HORIZONTAL_ALIGNMENT_LEFT, 72)

	var tabs := [["tokens", "TOKENS"], ["themes", "BOARDS"], ["dice", "DICE"]]
	for i in range(3):
		var key: String = tabs[i][0]
		var b := make_button(s, tabs[i][1], Vector2(36 + i * 222, 114), Vector2(206, 70),
			Color(0.32, 0.20, 0.58), func() -> void: open_shop(key), 29, true)
		shop_tab_buttons[key] = b

	shop_grid = Control.new()
	shop_grid.position = Vector2(0, 204)
	shop_grid.size = Vector2(720, 930)
	s.add_child(shop_grid)
	_build_dock(s, "SHOP")


func open_shop(tab: String) -> void:
	shop_tab = tab
	_refresh_shop()
	show_screen("shop")


func _shop_items() -> Array:
	if shop_tab == "tokens":
		return TOKEN_STYLES
	if shop_tab == "dice":
		return DICE_STYLES
	var out: Array = []
	for tname in THEMES.keys():
		out.append({"id": tname, "name": tname, "rarity": "THEME", "price": 0, "currency": "coins",
			"card": THEMES[tname]["bg_center"]})
	return out


func _is_owned(kind: String, id: String) -> bool:
	if kind == "tokens":
		return owned_tokens.has(id)
	if kind == "dice":
		return owned_dice.has(id)
	return true


func _is_equipped(kind: String, id: String) -> bool:
	if kind == "tokens":
		return equipped_token == id
	if kind == "dice":
		return equipped_dice == id
	return theme_name == id


func buy_or_equip(kind: String, item: Dictionary) -> void:
	var id: String = str(item["id"])
	if not _is_owned(kind, id):
		var price: int = int(item["price"])
		if str(item["currency"]) == "gems":
			if gems < price:
				toast("Gems kam hain — jeet kar kamao!")
				return
			gems -= price
		else:
			if coins < price:
				toast("Coins kam hain — Daily Bonus / Spin try karo!")
				return
			coins -= price
		if kind == "tokens":
			owned_tokens.append(id)
		elif kind == "dice":
			owned_dice.append(id)
		toast(str(item["name"]) + " unlock ho gaya!")
	if kind == "tokens":
		equipped_token = id
	elif kind == "dice":
		equipped_dice = id
	save_settings()
	_update_home()
	if kind == "themes":
		apply_ui_theme(id, false)
		open_shop("themes")
	else:
		_refresh_shop()
		if board:
			board.rebuild_board()
		if dice_view:
			dice_view.rebuild_cube()


func _refresh_shop() -> void:
	if shop_grid == null:
		return
	for key in shop_tab_buttons:
		var b: Button = shop_tab_buttons[key]
		var selected: bool = key == shop_tab
		b.add_theme_stylebox_override("normal",
			style_box_3d(Color(0.84, 0.56, 0.08) if selected else Color(0.32, 0.20, 0.58), 20, theme()["rim"]))
	_update_home()
	for child in shop_grid.get_children():
		child.queue_free()
	var items := _shop_items()
	for i in range(items.size()):
		var item: Dictionary = items[i]
		var pos := Vector2(36 + (i % 2) * 336, (i / 2) * 330)
		var card := make_panel(shop_grid, pos, Vector2(320, 312), item["card"], 26)
		_add_gloss_overlay(card, Vector2(320, 312), 24)
		make_label(card, str(item["rarity"]), Vector2(18, 12), 19, Color(1, 0.9, 0.45), HORIZONTAL_ALIGNMENT_LEFT, 200)
		make_label(card, str(item["name"]).to_upper(), Vector2(10, 40), 28, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 300)

		var preview := Ludo3D.ShopItem3DView.new()
		preview.game = self
		preview.kind = shop_tab
		preview.style_id = str(item["id"])
		preview.position = Vector2(30, 76)
		preview.size = Vector2(260, 150)
		card.add_child(preview)

		var id: String = str(item["id"])
		var btn_text := ""
		var btn_color := Color(0.85, 0.58, 0.08)
		if _is_equipped(shop_tab, id):
			btn_text = "EQUIPPED"
			btn_color = Color(0.16, 0.68, 0.32)
		elif _is_owned(shop_tab, id):
			btn_text = "EQUIP"
			btn_color = Color(0.20, 0.55, 0.90)
		else:
			btn_text = "%d %s" % [int(item["price"]), str(item["currency"])]
		var kind := shop_tab
		var captured := item
		make_button(card, btn_text, Vector2(54, 232), Vector2(212, 64), btn_color,
			func() -> void: buy_or_equip(kind, captured), 26, true)


func _build_setup() -> void:
	var s := new_screen("setup")
	var th := theme()
	setup_title = make_label(s, "Match Setup", Vector2(20, 40), 54, th["text"])
	make_label(s, "Players", Vector2(20, 150), 34, th["text"])
	for i in range(3):
		var count := i + 2
		var b := make_button(s, str(count), Vector2(150 + i * 150, 210), Vector2(120, 84), Color(0.35, 0.38, 0.55), func() -> void:
			_harvest_setup_names()
			player_count = count
			_refresh_setup()
		, 40)
		setup_count_buttons.append(b)
	for i in range(4):
		var row := make_panel(s, Vector2(60, 340 + i * 130), Vector2(600, 110), th["panel"], 22)
		var lbl := make_label(row, "", Vector2(26, 8), 30, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 380)
		var edit := make_edit(row, "", Vector2(26, 52), Vector2(360, 50), "Name (optional)")
		edit.add_theme_font_size_override("font_size", 26)
		edit.max_length = 14
		setup_name_edits.append(edit)
		var btn := make_button(row, "", Vector2(420, 18), Vector2(160, 74), Color(0.35, 0.38, 0.55), func() -> void: _setup_row_tapped(i), 28)
		setup_rows.append({"panel": row, "label": lbl, "button": btn, "edit": edit})
	make_button(s, "Start Game", Vector2(110, 920), Vector2(500, 100), Color(0.20, 0.78, 0.45), func() -> void: start_local_game(), 42)
	make_button(s, "Back", Vector2(110, 1050), Vector2(500, 80), Color(0.30, 0.32, 0.45), func() -> void: show_screen("home"), 32)


func open_setup(m: String) -> void:
	setup_mode = m
	setup_title.text = "VS Computer" if m == "computer" else "Local Multiplayer"
	_refresh_setup()
	show_screen("setup")


func seats_for_setup() -> Array:
	if setup_mode == "computer":
		if player_count == 2:
			return [human_color, (human_color + 2) % 4]
		var seats: Array = []
		for i in range(player_count):
			seats.append((human_color + i) % 4)
		return seats
	if player_count == 2:
		return [0, 2]
	if player_count == 3:
		return [0, 1, 2]
	return [0, 1, 2, 3]


func _harvest_setup_names() -> void:
	if current_screen != "setup":
		return
	for i in range(mini(setup_name_edits.size(), 4)):
		custom_names[i] = (setup_name_edits[i] as LineEdit).text.strip_edges()


func _refresh_setup() -> void:
	for i in range(3):
		var b: Button = setup_count_buttons[i]
		var selected := player_count == i + 2
		b.add_theme_stylebox_override("normal", style_box(Color(0.20, 0.78, 0.45) if selected else Color(0.35, 0.38, 0.55), 22, Color(1, 1, 1, 0.55), 3))
	var seats := seats_for_setup()
	for i in range(4):
		var row: Dictionary = setup_rows[i]
		var panel: Panel = row["panel"]
		var lbl: Label = row["label"]
		var btn: Button = row["button"]
		if i < seats.size():
			panel.visible = true
			var seat: int = seats[i]
			panel.add_theme_stylebox_override("panel", style_box(pcolor(seat).darkened(0.15), 22, Color(1, 1, 1, 0.5), 2))
			var edit: LineEdit = row["edit"]
			edit.text = custom_names[i]
			if setup_mode == "computer":
				lbl.text = ("You — " + COLOR_NAMES[seat]) if i == 0 else ("Computer " + COLOR_NAMES[seat])
				edit.placeholder_text = player_name if i == 0 else "Bot name (optional)"
				btn.text = COLOR_NAMES[seat]
				btn.visible = i == 0
			else:
				var human: bool = local_seat_human[i]
				lbl.text = ("Player %d — " % (i + 1) + COLOR_NAMES[seat]) if human else ("Computer " + COLOR_NAMES[seat])
				edit.placeholder_text = ("Player %d" % (i + 1)) if human else "Bot name (optional)"
				btn.text = "Human" if human else "AI"
				btn.visible = true
		else:
			panel.visible = false


func _setup_row_tapped(i: int) -> void:
	_harvest_setup_names()
	if setup_mode == "computer":
		if i == 0:
			human_color = (human_color + 1) % 4
	else:
		local_seat_human[i] = not local_seat_human[i]
		if not local_seat_human.slice(0, player_count).has(true):
			local_seat_human[i] = true
			toast("Kam az kam ek Human zaroor ho")
	_refresh_setup()


func _build_settings() -> void:
	var s := new_screen("settings")
	var th := theme()
	make_label(s, "Settings", Vector2(20, 40), 54, th["text"])
	make_label(s, "Player name", Vector2(60, 150), 30, th["text"], HORIZONTAL_ALIGNMENT_LEFT, 600)
	settings_name_edit = make_edit(s, player_name, Vector2(60, 200), Vector2(600, 76), "Your name")
	make_label(s, "Online server URL", Vector2(60, 300), 30, th["text"], HORIZONTAL_ALIGNMENT_LEFT, 600)
	settings_url_edit = make_edit(s, server_url, Vector2(60, 350), Vector2(600, 76), "http://server:8765")
	make_label(s, "Board theme", Vector2(60, 460), 30, th["text"], HORIZONTAL_ALIGNMENT_LEFT, 600)
	settings_theme_label = make_label(s, theme_name, Vector2(60, 515), 36, th["accent"], HORIZONTAL_ALIGNMENT_LEFT, 300)
	make_button(s, "Change", Vector2(420, 505), Vector2(240, 76), Color(0.62, 0.35, 0.95), func() -> void:
		var names := THEMES.keys()
		theme_name = names[(names.find(theme_name) + 1) % names.size()]
		settings_theme_label.text = theme_name
		save_settings()
		_update_bg_uniforms()
		_rebuild_all()
		open_settings()
	, 30)
	var toggles := [["sound", "Sound"], ["music", "Music"], ["vibration", "Vibration"], ["vibe", "Friendly Vibe (Roman Urdu)"]]
	for i in range(toggles.size()):
		var key: String = toggles[i][0]
		make_label(s, toggles[i][1], Vector2(60, 624 + i * 98), 32 if key == "vibe" else 34, th["text"], HORIZONTAL_ALIGNMENT_LEFT, 390)
		var b := make_button(s, "", Vector2(470, 612 + i * 98), Vector2(190, 72), Color(0.35, 0.38, 0.55), func() -> void: _toggle_setting(key), 30)
		settings_toggles[key] = b
	make_button(s, "Save", Vector2(110, 1018), Vector2(500, 88), Color(0.20, 0.78, 0.45), func() -> void:
		player_name = settings_name_edit.text.strip_edges()
		if player_name == "":
			player_name = "SYBER"
		server_url = settings_url_edit.text.strip_edges().trim_suffix("/")
		save_settings()
		_update_home()
		toast("Settings saved")
		show_screen("home")
	, 38)
	make_button(s, "Back", Vector2(110, 1122), Vector2(500, 76), Color(0.30, 0.32, 0.45), func() -> void: show_screen("home"), 32)


func open_settings() -> void:
	settings_name_edit.text = player_name
	settings_url_edit.text = server_url
	settings_theme_label.text = theme_name
	_refresh_toggles()
	show_screen("settings")


func _refresh_toggles() -> void:
	var values := {"sound": sound_on, "music": music_on, "vibration": vibration_on, "vibe": vibe_on}
	for key in settings_toggles:
		var b: Button = settings_toggles[key]
		b.text = "ON" if values[key] else "OFF"
		b.add_theme_stylebox_override("normal", style_box(Color(0.20, 0.78, 0.45) if values[key] else Color(0.45, 0.30, 0.35), 22, Color(1, 1, 1, 0.55), 3))


func _toggle_setting(key: String) -> void:
	if key == "sound":
		sound_on = not sound_on
		if game_sound_icon:
			game_sound_icon.texture = Ludo3D.load_tex("res://assets/ui/" + ("sound_on.png" if sound_on else "sound_off.png"))
	elif key == "music":
		music_on = not music_on
		_play_music()
	elif key == "vibe":
		vibe_on = not vibe_on
		if vibe_on:
			vibe_toast("Friendly Vibe ON ho gayi hai!")
		elif vibe_card:
			vibe_card.visible = false
	else:
		vibration_on = not vibration_on
	save_settings()
	_refresh_toggles()


func _rebuild_all() -> void:
	var was := current_screen
	for key in screens:
		screens[key].queue_free()
	screens.clear()
	chips.clear()
	chip_labels.clear()
	chip_star_rows.clear()
	hud_views.clear()
	shop_tab_buttons.clear()
	bubble_labels.clear()
	setup_rows.clear()
	setup_name_edits.clear()
	setup_count_buttons.clear()
	settings_toggles.clear()
	_build_screens()
	_update_home()
	show_screen(was if was != "" else "home")
	if was == "game":
		set_message(engine.last_message if mode != "online" else message_label.text)
		snap_tokens()
		update_chips()
		refresh_roll_button()
	elif was == "shop":
		_refresh_shop()
	queue_redraw()


func _build_help() -> void:
	var s := new_screen("help")
	var th := theme()
	make_label(s, "How to Play", Vector2(20, 40), 54, th["text"])
	var rules := """Roll a 6 to bring a token out of base.

Move tokens around the board to your
     home column, then exact roll to finish.

Land on an opponent to capture it —
     it goes back to base. Star cells are safe.

Rolling 6, capturing, or finishing a
     token gives an extra turn.

Three 6s in a row loses your turn.

First to bring all 4 tokens home wins!

Online modes: Coming Soon.
     Abhi Offline Mode Active hai —
     VS Computer aur Local khelein."""
	var l := make_label(s, rules, Vector2(60, 160), 32, th["text"], HORIZONTAL_ALIGNMENT_LEFT, 620)
	l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	make_button(s, "Back", Vector2(110, 1080), Vector2(500, 84), Color(0.30, 0.32, 0.45), func() -> void: show_screen("home"), 32)


func _build_lobby() -> void:
	var s := new_screen("lobby")
	var th := theme()
	make_label(s, "Online Room", Vector2(20, 50), 54, th["text"])
	make_label(s, "Room Code", Vector2(20, 160), 30, th["text"])
	lobby_code_label = make_label(s, "------", Vector2(20, 205), 84, th["accent"])
	make_label(s, "Share this code with friends", Vector2(20, 315), 26, Color(1, 1, 1, 0.75))
	make_panel(s, Vector2(60, 390), Vector2(600, 360), th["panel"], 26)
	lobby_players_label = make_label(s, "", Vector2(90, 420), 36, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 560)
	lobby_status_label = make_label(s, "", Vector2(20, 790), 30, th["text"])
	lobby_start_button = make_button(s, "Start Game", Vector2(110, 870), Vector2(500, 100), Color(0.20, 0.78, 0.45), func() -> void: online_action("start"), 42)
	make_button(s, "Leave Room", Vector2(110, 1010), Vector2(500, 84), Color(0.75, 0.30, 0.35), func() -> void: leave_online(), 34)

	var j := new_screen("lobby_join")
	make_label(j, "Join Room", Vector2(20, 90), 58, th["text"])
	make_label(j, "Enter 6-character room code", Vector2(20, 210), 30, th["text"])
	join_code_edit = make_edit(j, "", Vector2(110, 300), Vector2(500, 96), "ABC123")
	join_code_edit.alignment = HORIZONTAL_ALIGNMENT_CENTER
	join_code_edit.max_length = 6
	make_button(j, "Join", Vector2(110, 450), Vector2(500, 100), Color(0.20, 0.78, 0.45), func() -> void:
		var code := join_code_edit.text.strip_edges().to_upper()
		if code.length() != 6:
			toast("6-character code likhein")
			return
		start_join_room(code)
	, 42)
	make_button(j, "Back", Vector2(110, 590), Vector2(500, 84), Color(0.30, 0.32, 0.45), func() -> void: show_screen("home"), 32)


func draw_hud(c: Control, seat: int) -> void:
	var th := theme()
	var ctr := Vector2(44, 43)
	var active_turn := seat == current_turn() and current_winner() == -1
	c.draw_circle(ctr + Vector2(0, 3), 34, Color(0, 0, 0, 0.40))
	c.draw_circle(ctr, 34, th["frame_gold"])
	c.draw_circle(ctr, 29, pcolor(seat).darkened(0.25))
	if active_turn:
		var frac := 1.0
		if turn_timer_active:
			frac = clampf(turn_time_left / 15.0, 0.0, 1.0)
		c.draw_arc(ctr, 39, -PI / 2.0, -PI / 2.0 + TAU * frac, 48,
			Color(0.35, 0.95, 0.45) if frac > 0.34 else Color(0.98, 0.35, 0.3), 6.0)
		c.draw_arc(ctr, 39, 0, TAU, 48, Color(1, 0.85, 0.25, 0.35), 2.0)


func _build_game() -> void:
	var s := new_screen("game")
	var th := theme()

	# Top bar: pause, coins, gems, sound, theme, quit.
	var pause_btn := make_button(s, "", Vector2(16, 16), Vector2(72, 66), Color(0.14, 0.20, 0.40),
		func() -> void: open_pause(), 30, true)
	make_tex_icon(pause_btn, "pause", Vector2(16, 13), Vector2(40, 40))

	make_hud_pill(s, Vector2(98, 16), Vector2(168, 66))
	make_tex_icon(s, "coin", Vector2(106, 25), Vector2(46, 46))
	game_coins_label = make_label(s, str(coins), Vector2(156, 30), 28, th["accent"], HORIZONTAL_ALIGNMENT_LEFT, 102)

	make_hud_pill(s, Vector2(276, 16), Vector2(146, 66))
	make_tex_icon(s, "gem", Vector2(284, 25), Vector2(46, 46))
	game_gems_label = make_label(s, str(gems), Vector2(334, 30), 28, Color(0.55, 0.9, 1.0), HORIZONTAL_ALIGNMENT_LEFT, 82)

	game_sound_icon = null
	var snd_btn := make_button(s, "", Vector2(434, 16), Vector2(72, 66), Color(0.14, 0.20, 0.40),
		func() -> void: _toggle_setting("sound"), 24, true)
	game_sound_icon = make_tex_icon(snd_btn, "sound_on" if sound_on else "sound_off", Vector2(14, 11), Vector2(44, 44))

	var theme_btn := make_button(s, "", Vector2(516, 16), Vector2(72, 66), Color(0.14, 0.20, 0.40),
		func() -> void:
			var names := THEMES.keys()
			apply_ui_theme(names[(names.find(theme_name) + 1) % names.size()], false)
			toast(theme_name)
	, 24, true)
	make_tex_icon(theme_btn, "themes", Vector2(14, 11), Vector2(44, 44))

	var close_btn := make_button(s, "", Vector2(598, 16), Vector2(106, 66), Color(0.56, 0.16, 0.22),
		func() -> void: quit_to_home(), 26, true)
	make_tex_icon(close_btn, "close", Vector2(10, 15), Vector2(36, 36))
	make_label(close_btn, "EXIT", Vector2(44, 18), 22, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 58)

	# 4 corner player HUDs around the 3D board.
	var chip_pos := [Vector2(18, 96), Vector2(476, 96), Vector2(476, 898), Vector2(18, 898)]
	for i in range(4):
		var chip := make_panel(s, chip_pos[i], Vector2(226, 86), pcolor(i).darkened(0.28), 20)
		var hv := HudView.new()
		hv.game = self
		hv.seat = i
		hv.position = Vector2(2, 0)
		hv.size = Vector2(88, 86)
		chip.add_child(hv)
		hud_views.append(hv)
		make_tex_icon(chip, "avatar_%d" % i, Vector2(17, 14), Vector2(58, 58))
		var lbl := make_label(chip, COLOR_NAMES[i], Vector2(92, 10), 24, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 128)
		lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		chips.append(chip)
		chip_labels.append(lbl)
		var stars_row: Array = []
		for k in range(4):
			var st := make_tex_icon(chip, "star_dim", Vector2(92 + k * 28, 48), Vector2(24, 24))
			stars_row.append(st)
		chip_star_rows.append(stars_row)
		var bubble := make_label(s, "", chip_pos[i] + Vector2(-10, -34 if i >= 2 else 90), 24, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 246)
		bubble.z_index = 30
		bubble.modulate.a = 0.0
		bubble_labels.append(bubble)
	timer_bar = null

	# Real 3D Ludo Board!
	board = Ludo3D.Board3DView.new()
	board.game = self
	board.position = BOARD_POS
	board.size = Vector2(BOARD_SIZE, BOARD_SIZE)
	s.add_child(board)

	capture_particles = _make_particles(board, 45, 0.75)
	confetti_particles = _make_particles(s, 160, 2.4)
	confetti_particles.position = Vector2(360, -20)
	confetti_particles.emission_shape = CPUParticles2D.EMISSION_SHAPE_RECTANGLE
	confetti_particles.emission_rect_extents = Vector2(360, 10)
	confetti_particles.direction = Vector2(0, 1)
	confetti_particles.spread = 25.0
	confetti_particles.gravity = Vector2(0, 420)
	confetti_particles.initial_velocity_min = 180.0
	confetti_particles.initial_velocity_max = 380.0

	# Real 3D Tumbling Dice Tray centered cleanly between top or bottom corner HUDs.
	dice_view = Ludo3D.Dice3DView.new()
	dice_view.game = self
	dice_view.position = Vector2(303, 86)
	dice_view.size = Vector2(114, 114)
	dice_view.z_index = 25
	s.add_child(dice_view)
	roll_button = null

	message_label = make_label(s, "", Vector2(20, 1002), 32, th["text"])
	make_label(s, "Tap 3D dice tray to roll - tap glowing pawn to move", Vector2(20, 1052), 23, Color(1, 1, 1, 0.70))

	# Bottom bar: Chat / Emoji / Vibe.
	var chat_btn := make_button(s, "", Vector2(64, 1114), Vector2(184, 82), Color(0.18, 0.34, 0.68),
		func() -> void: toggle_chat(), 26, true)
	make_tex_icon(chat_btn, "chat", Vector2(14, 17), Vector2(48, 48))
	make_label(chat_btn, "CHAT", Vector2(68, 22), 27, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 108)

	var face_btn := make_button(s, "", Vector2(268, 1114), Vector2(184, 82), Color(0.52, 0.28, 0.72),
		func() -> void: toggle_chat(), 26, true)
	make_tex_icon(face_btn, "emoji", Vector2(14, 17), Vector2(48, 48))
	make_label(face_btn, "EMOJI", Vector2(68, 22), 27, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 108)

	game_vibe_button = make_button(s, "", Vector2(472, 1114), Vector2(184, 82), Color(0.64, 0.42, 0.08),
		func() -> void:
			_toggle_setting("vibe")
			_refresh_vibe_button()
	, 25, true)
	make_tex_icon(game_vibe_button, "gift", Vector2(14, 17), Vector2(48, 48))
	var vibe_lbl := make_label(game_vibe_button, "", Vector2(68, 24), 24, Color.WHITE, HORIZONTAL_ALIGNMENT_LEFT, 112)
	game_vibe_button.set_meta("label", vibe_lbl)
	_refresh_vibe_button()

	_build_pause_overlay(s)
	_build_chat_panel(s)
	_build_winner_overlay(s)


func _refresh_vibe_button() -> void:
	if game_vibe_button and game_vibe_button.has_meta("label"):
		(game_vibe_button.get_meta("label") as Label).text = "VIBE " + ("ON" if vibe_on else "OFF")


func _make_particles(parent: Node, amount: int, lifetime: float) -> CPUParticles2D:
	var p := CPUParticles2D.new()
	p.amount = amount
	p.lifetime = lifetime
	p.one_shot = true
	p.explosiveness = 0.9
	p.emitting = false
	p.direction = Vector2(0, -1)
	p.spread = 180.0
	p.gravity = Vector2(0, 500)
	p.initial_velocity_min = 140.0
	p.initial_velocity_max = 340.0
	p.scale_amount_min = 3.0
	p.scale_amount_max = 7.0
	p.z_index = 50
	parent.add_child(p)
	return p


func burst_particles(pos: Vector2, color: Color) -> void:
	capture_particles.position = pos
	capture_particles.color = color
	capture_particles.restart()


func _build_pause_overlay(parent: Control) -> void:
	pause_overlay = Control.new()
	pause_overlay.position = Vector2.ZERO
	pause_overlay.size = Vector2(720, 1280)
	pause_overlay.visible = false
	pause_overlay.z_index = 60
	parent.add_child(pause_overlay)
	var dim := ColorRect.new()
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	dim.color = Color(0, 0, 0, 0.62)
	pause_overlay.add_child(dim)
	make_panel(pause_overlay, Vector2(90, 300), Vector2(540, 640), Color(0.14, 0.12, 0.32, 0.97), 30)
	make_label(pause_overlay, "Paused", Vector2(90, 340), 52, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 540)
	make_button(pause_overlay, "Resume", Vector2(150, 440), Vector2(420, 88), Color(0.20, 0.78, 0.45), func() -> void: close_pause(), 38)
	make_button(pause_overlay, "Restart", Vector2(150, 552), Vector2(420, 88), Color(0.20, 0.65, 0.95), func() -> void:
		close_pause()
		restart_game()
	, 38)
	make_button(pause_overlay, "Resign", Vector2(150, 664), Vector2(420, 88), Color(0.95, 0.60, 0.15), func() -> void:
		close_pause()
		resign_game()
	, 38)
	make_button(pause_overlay, "Quit to Home", Vector2(150, 776), Vector2(420, 88), Color(0.75, 0.30, 0.35), func() -> void:
		close_pause()
		quit_to_home()
	, 38)


func open_pause() -> void:
	paused_game = true
	pause_overlay.visible = true


func close_pause() -> void:
	paused_game = false
	pause_overlay.visible = false


func _build_chat_panel(parent: Control) -> void:
	chat_panel = Control.new()
	chat_panel.position = Vector2.ZERO
	chat_panel.size = Vector2(720, 1280)
	chat_panel.visible = false
	chat_panel.z_index = 55
	parent.add_child(chat_panel)
	var dim := ColorRect.new()
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	dim.color = Color(0, 0, 0, 0.45)
	chat_panel.add_child(dim)
	make_panel(chat_panel, Vector2(40, 560), Vector2(640, 660), Color(0.14, 0.12, 0.32, 0.98), 28)
	make_label(chat_panel, "Quick Chat", Vector2(40, 585), 40, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 640)
	chat_history = make_label(chat_panel, "", Vector2(70, 650), 27, Color(1, 1, 1, 0.9), HORIZONTAL_ALIGNMENT_LEFT, 580)
	chat_history.size = Vector2(580, 210)
	chat_history.vertical_alignment = VERTICAL_ALIGNMENT_BOTTOM
	chat_history.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	for i in range(QUICK_CHAT.size()):
		var msg: String = QUICK_CHAT[i]
		make_button(chat_panel, msg, Vector2(70 + (i % 2) * 300, 885 + (i / 2) * 86), Vector2(280, 72), Color(0.30, 0.45, 0.75), func() -> void: send_chat(msg), 27)
	for i in range(EMOJIS.size()):
		var em: String = EMOJIS[i]
		make_button(chat_panel, em, Vector2(70 + i * 98, 1145), Vector2(86, 64), Color(0.45, 0.35, 0.65), func() -> void: send_chat(em), 34)
	make_button(chat_panel, "X", Vector2(600, 575), Vector2(64, 64), Color(0.75, 0.30, 0.35), func() -> void: toggle_chat(), 32)


func toggle_chat() -> void:
	chat_panel.visible = not chat_panel.visible
	if chat_panel.visible:
		_refresh_chat_history()


func _build_winner_overlay(parent: Control) -> void:
	winner_overlay = Control.new()
	winner_overlay.position = Vector2.ZERO
	winner_overlay.size = Vector2(720, 1280)
	winner_overlay.visible = false
	winner_overlay.z_index = 70
	parent.add_child(winner_overlay)
	var dim := ColorRect.new()
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	dim.color = Color(0, 0, 0, 0.55)
	winner_overlay.add_child(dim)
	make_panel(winner_overlay, Vector2(70, 330), Vector2(580, 560), Color(0.16, 0.13, 0.36, 0.98), 34)
	make_tex_icon(winner_overlay, "crown", Vector2(290, 352), Vector2(140, 120))
	winner_title = make_label(winner_overlay, "", Vector2(70, 490), 54, Color.WHITE, HORIZONTAL_ALIGNMENT_CENTER, 580)
	winner_subtitle = make_label(winner_overlay, "", Vector2(70, 570), 34, Color(1, 0.9, 0.5), HORIZONTAL_ALIGNMENT_CENTER, 580)
	winner_rematch_button = make_button(winner_overlay, "Play Again", Vector2(140, 670), Vector2(440, 92), Color(0.20, 0.78, 0.45), func() -> void:
		winner_overlay.visible = false
		restart_game()
	, 40)
	make_button(winner_overlay, "Home", Vector2(140, 785), Vector2(440, 84), Color(0.30, 0.32, 0.45), func() -> void:
		winner_overlay.visible = false
		quit_to_home()
	, 36)


# ------------------------------------------------------------ token positions

func grid_to_px(gx: float, gy: float) -> Vector2:
	return Vector2(gx * CELL, gy * CELL)


func _stack_info(player: int, token: int, progress: int) -> Array:
	var index := 0
	var count := 0
	for p in range(4):
		for t in range(4):
			var other: int = display_tokens[p][t]
			var same := false
			if progress >= 0 and progress <= 50 and other >= 0 and other <= 50:
				same = LudoRules.absolute_cell(p, other) == LudoRules.absolute_cell(player, progress)
			elif progress >= 51 and other == progress and p == player:
				same = true
			if same:
				if p == player and t == token:
					index = count
				count += 1
	return [index, maxi(count, 1)]


func token_px(player: int, token: int, progress: int) -> Vector2:
	var g: Vector2 = LudoRules.token_position(player, token, progress)
	var pos := grid_to_px(g.x, g.y)
	if progress >= 0 and progress < 56:
		var info := _stack_info(player, token, progress)
		var count: int = info[1]
		if count == 2:
			pos += Vector2(-0.20, 0.02) * CELL if info[0] == 0 else Vector2(0.20, 0.02) * CELL
		elif count >= 3:
			var offsets := [Vector2(-0.20, -0.16), Vector2(0.20, -0.16), Vector2(-0.20, 0.20), Vector2(0.20, 0.20)]
			pos += offsets[mini(info[0], 3)] * CELL
	return pos


func snap_tokens() -> void:
	for p in range(4):
		for t in range(4):
			token_pos[p][t] = token_px(p, t, display_tokens[p][t])
			token_hop_y[p][t] = 0.0
			token_scale[p][t] = 1.0
			token_squash[p][t] = Vector2.ONE


# --------------------------------------------------------------- game common

func current_turn() -> int:
	if mode == "online":
		return int(online_state.get("turn", 0))
	return engine.turn


func current_winner() -> int:
	if mode == "online":
		return int(online_state.get("winner", -1))
	return engine.winner


func current_movable() -> Array:
	if mode == "online":
		var m: Array = online_state.get("movable", [])
		var out: Array = []
		for v in m:
			out.append(int(v))
		return out
	return engine.current_legal_moves()


func can_human_move() -> bool:
	if animating or paused_game or current_winner() != -1:
		return false
	if mode == "online":
		return online_started and current_turn() == your_seat \
			and str(online_state.get("phase", "")) == "move"
	return not seat_ai[engine.turn] and engine.phase == LudoRules.PHASE_MOVE


func can_human_roll() -> bool:
	if animating or paused_game or current_winner() != -1:
		return false
	if mode == "online":
		return online_started and current_turn() == your_seat \
			and str(online_state.get("phase", "")) == "roll"
	return not seat_ai[engine.turn] and engine.phase == LudoRules.PHASE_ROLL


func update_chips() -> void:
	var turn_seat := current_turn()
	_place_dice_for_turn(turn_seat)
	var gold_tex := Ludo3D.load_tex("res://assets/ui/star_gold.png")
	var dim_tex := Ludo3D.load_tex("res://assets/ui/star_dim.png")
	for i in range(4):
		var chip: Panel = chips[i]
		var lbl: Label = chip_labels[i]
		var in_game: bool = mode == "online" or seat_active[i]
		chip.visible = in_game
		if not in_game:
			continue
		var finished := 0
		for t in range(4):
			if display_tokens[i][t] == 56:
				finished += 1
		lbl.text = seat_names[i].replace("Computer ", "")
		if i < chip_star_rows.size():
			for k in range(4):
				(chip_star_rows[i][k] as TextureRect).texture = gold_tex if k < finished else dim_tex
		var col: Color = pcolor(i).darkened(0.08 if i == turn_seat else 0.44)
		chip.add_theme_stylebox_override("panel", style_box(col, 20,
			Color(1, 0.88, 0.30) if i == turn_seat else Color(1, 1, 1, 0.30), 4 if i == turn_seat else 2))
		chip.scale = Vector2(1.04, 1.04) if i == turn_seat else Vector2.ONE
		chip.pivot_offset = chip.size / 2.0
		if i < hud_views.size():
			hud_views[i].queue_redraw()
	_update_home()


func _place_dice_for_turn(seat: int) -> void:
	if dice_view == null or animating:
		return
	var target := Vector2(303, 86) if seat in [0, 1] else Vector2(303, 890)
	if dice_view.position.distance_to(target) > 4.0:
		var tw := create_tween()
		tw.tween_property(dice_view, "position", target, 0.35).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)


func set_message(text: String) -> void:
	message_label.text = text


func refresh_roll_button() -> void:
	pass


func start_turn_timer() -> void:
	turn_time_left = 15.0
	turn_timer_active = mode != "online" and current_winner() == -1 \
		and not seat_ai[engine.turn]


func _on_turn_timeout() -> void:
	if mode == "online" or animating or paused_game:
		return
	if can_human_roll():
		toast("Time up — auto roll")
		do_local_roll()
	elif can_human_move():
		var moves := engine.current_legal_moves()
		if not moves.is_empty():
			toast("Time up — auto move")
			do_local_move(int(moves[0]))


func animate_dice(final_value: int) -> void:
	var my_game := game_id
	play_sound("dice")
	dice_view._rolling = true
	var target := Ludo3D.dice_target_rotation(final_value)
	var spin_target := target + Vector3(720.0, 540.0, 360.0)
	if dice_view.cube:
		var c := dice_view.cube
		var tw := create_tween()
		tw.set_parallel(true)
		tw.tween_property(c, "rotation_degrees", spin_target, 0.56).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)
		tw.tween_property(c, "position:y", 1.35, 0.24).set_trans(Tween.TRANS_QUAD).set_ease(Tween.EASE_OUT)
		tw.chain().tween_property(c, "position:y", 0.0, 0.30).set_trans(Tween.TRANS_BOUNCE).set_ease(Tween.EASE_OUT)
		await tw.finished
	else:
		await get_tree().create_timer(0.54).timeout
	dice_view._rolling = false
	if my_game != game_id:
		return
	dice_view.set_face(final_value)
	await get_tree().create_timer(0.42).timeout


func _hop_once(player: int, token: int, target: Vector2, duration: float) -> void:
	var start: Vector2 = token_pos[player][token]
	play_sound("hop")
	var tw := create_tween()
	tw.tween_method(func(t: float) -> void:
		token_pos[player][token] = start.lerp(target, t)
		token_hop_y[player][token] = sin(t * PI) * 0.65
		token_scale[player][token] = 1.0 + sin(t * PI) * 0.20
	, 0.0, 1.0, duration)
	await tw.finished
	token_pos[player][token] = target
	token_hop_y[player][token] = 0.0
	token_scale[player][token] = 1.0
	var sq := create_tween()
	sq.tween_method(func(v: Vector2) -> void: token_squash[player][token] = v, Vector2.ONE, Vector2(1.26, 0.72), 0.07)
	sq.tween_method(func(v: Vector2) -> void: token_squash[player][token] = v, Vector2(1.26, 0.72), Vector2(0.92, 1.12), 0.08)
	sq.tween_method(func(v: Vector2) -> void: token_squash[player][token] = v, Vector2(0.92, 1.12), Vector2.ONE, 0.08)
	await sq.finished


func animate_token_steps(player: int, token: int, from_progress: int, to_progress: int) -> void:
	var my_game := game_id
	animating = true
	if from_progress == -1:
		display_tokens[player][token] = to_progress
		await _hop_once(player, token, token_px(player, token, to_progress), 0.34)
	else:
		var step := from_progress
		while step < to_progress:
			step += 1
			display_tokens[player][token] = step
			await _hop_once(player, token, token_px(player, token, step), 0.19)
	if my_game != game_id:
		return
	display_tokens[player][token] = to_progress
	snap_tokens()
	animating = false


# ---------------------------------------------------------------- local game

func start_local_game() -> void:
	animating = false
	paused_game = false
	turn_timer_active = false
	_harvest_setup_names()
	mode = setup_mode
	var seats := seats_for_setup()
	seat_active = [false, false, false, false]
	seat_ai = [true, true, true, true]
	seat_names = COLOR_NAMES.duplicate()
	profile_seat = int(seats[0])
	for i in range(seats.size()):
		var seat: int = seats[i]
		seat_active[seat] = true
		var entered: String = custom_names[i]
		if setup_mode == "computer":
			seat_ai[seat] = i != 0
			seat_names[seat] = entered if entered != "" else (player_name if i == 0 else "Computer " + COLOR_NAMES[seat])
		else:
			seat_ai[seat] = not local_seat_human[i]
			seat_names[seat] = entered if entered != "" else (("Player %d" % (i + 1)) if local_seat_human[i] else "Computer " + COLOR_NAMES[seat])
	engine.reset_game(seat_active, profile_seat)
	game_id += 1
	reward_claimed = false
	chat_log.clear()
	sync_display_from_engine()
	snap_tokens()
	if dice_view:
		dice_view._rolling = false
		dice_view.set_face(6)
	set_message(engine.last_message)
	update_chips()
	refresh_roll_button()
	start_turn_timer()
	show_screen("game")
	music_player.stop()
	maybe_ai_turn()


func sync_display_from_engine() -> void:
	for p in range(4):
		for t in range(4):
			display_tokens[p][t] = engine.tokens[p][t]


func on_dice_tapped() -> void:
	if not can_human_roll():
		return
	if mode == "online":
		online_action("roll")
	else:
		do_local_roll()


func do_local_roll() -> void:
	if not can_human_roll():
		return
	turn_timer_active = false
	var my_game := game_id
	var value := rng.randi_range(1, 6)
	animating = true
	refresh_roll_button()
	await animate_dice(value)
	if my_game != game_id:
		return
	animating = false
	engine.roll_dice_value(value)
	if value == 6:
		vibe_toast("Oye hoye, 6 aa gaya! Ab chal dikhao!")
	set_message(engine.last_message)
	update_chips()
	refresh_roll_button()
	if engine.phase == LudoRules.PHASE_PASS:
		await get_tree().create_timer(0.95).timeout
		if my_game != game_id:
			return
		engine.pass_turn()
		after_local_turn_change()
	else:
		start_turn_timer()
		refresh_roll_button()


func on_board_tapped(pos: Vector2) -> void:
	if not can_human_move():
		return
	var turn_seat := current_turn()
	var best := -1
	var best_dist := 62.0
	for t in current_movable():
		var p2d := board.pawn_screen_pos(turn_seat, t)
		if p2d.x < -100:
			p2d = token_pos[turn_seat][t]
		var dist: float = pos.distance_to(p2d)
		if dist < best_dist:
			best_dist = dist
			best = int(t)
	if best == -1:
		return
	if mode == "online":
		online_action("move", best)
	else:
		do_local_move(best)


func do_local_move(token: int) -> void:
	if not can_human_move() or not engine.current_legal_moves().has(token):
		return
	turn_timer_active = false
	var my_game := game_id
	var player: int = engine.turn
	var result: Dictionary = engine.apply_move(token)
	if result.is_empty():
		return
	refresh_roll_button()
	await animate_token_steps(player, token, int(result["from"]), int(result["to"]))
	if my_game != game_id:
		return
	sync_display_from_engine()
	snap_tokens()
	if int(result["captured"]) > 0:
		play_sound("capture")
		vibe_toast("Kya baat hai, goti kaat di!")
		vibrate(90)
		shake = 7.0
		var bpos := board.pawn_screen_pos(player, token)
		burst_particles(bpos if bpos.x > -100 else token_pos[player][token], pcolor(player))
		maybe_ai_chat_bubble(player)
	set_message(engine.last_message)
	update_chips()
	if engine.winner != -1:
		on_game_won(engine.winner)
		return
	after_local_turn_change()


func after_local_turn_change() -> void:
	set_message(engine.last_message)
	update_chips()
	refresh_roll_button()
	start_turn_timer()
	maybe_ai_turn()


func maybe_ai_turn() -> void:
	if mode == "online" or engine.winner != -1 or paused_game:
		return
	if not seat_ai[engine.turn]:
		return
	var my_game := game_id
	await get_tree().create_timer(0.75).timeout
	while my_game == game_id and mode != "online" and engine.winner == -1 \
			and seat_ai[engine.turn] and current_screen == "game":
		while paused_game:
			await get_tree().create_timer(0.25).timeout
		if my_game != game_id:
			return
		var value := rng.randi_range(1, 6)
		animating = true
		refresh_roll_button()
		await animate_dice(value)
		if my_game != game_id:
			return
		animating = false
		engine.roll_dice_value(value)
		set_message(engine.last_message)
		update_chips()
		if engine.phase == LudoRules.PHASE_PASS:
			await get_tree().create_timer(0.95).timeout
			if my_game != game_id:
				return
			engine.pass_turn()
			set_message(engine.last_message)
			update_chips()
			continue
		await get_tree().create_timer(0.45).timeout
		if my_game != game_id:
			return
		var token: int = engine.choose_ai_move(engine.turn, engine.dice)
		if token == -1:
			break
		var player: int = engine.turn
		var result: Dictionary = engine.apply_move(token)
		await animate_token_steps(player, token, int(result["from"]), int(result["to"]))
		if my_game != game_id:
			return
		sync_display_from_engine()
		snap_tokens()
		if int(result["captured"]) > 0:
			play_sound("capture")
			vibe_toast("Oho! Bot ne goti kaat di, badla lo!")
			shake = 7.0
			var bpos := board.pawn_screen_pos(player, token)
			burst_particles(bpos if bpos.x > -100 else token_pos[player][token], pcolor(player))
			show_bubble(player, EMOJIS[rng.randi_range(0, EMOJIS.size() - 1)])
		set_message(engine.last_message)
		update_chips()
		if engine.winner != -1:
			on_game_won(engine.winner)
			return
		await get_tree().create_timer(0.55).timeout
	if my_game != game_id:
		return
	refresh_roll_button()
	start_turn_timer()
	if mode != "online" and engine.winner == -1 and not seat_ai[engine.turn]:
		play_sound("turn")
		vibrate(35)
		vibe_toast("Tumhari baari hai, chal dikhao!")


func restart_game() -> void:
	if mode == "online":
		if current_winner() != -1:
			online_action("rematch")
		else:
			toast("Online restart sirf game khatam honay par")
		return
	start_local_game()


func resign_game() -> void:
	if mode == "online":
		online_action("resign")
		return
	var humans := 0
	for p in range(4):
		if seat_active[p] and not seat_ai[p]:
			humans += 1
	if humans > 1 and not seat_ai[engine.turn] and engine.winner == -1:
		var seat: int = engine.turn
		seat_active[seat] = false
		seat_ai[seat] = true
		engine.active[seat] = false
		toast(seat_names[seat] + " resigned")
		vibe_toast(seat_names[seat] + " ne haar maan li!")
		var remaining: Array = []
		for p in range(4):
			if seat_active[p]:
				remaining.append(p)
		if remaining.size() <= 1:
			if remaining.size() == 1:
				engine.winner = int(remaining[0])
				on_game_won(engine.winner)
			return
		engine.consecutive_sixes = 0
		engine.turn = engine.next_active_seat(seat)
		engine.phase = LudoRules.PHASE_ROLL
		engine.last_message = seat_names[engine.turn] + " to roll"
		after_local_turn_change()
		return
	var leader := -1
	var best := -1
	for p in range(4):
		if seat_active[p] and p != profile_seat:
			var score := 0
			for t in range(4):
				score += maxi(0, engine.tokens[p][t])
			if score > best:
				best = score
				leader = p
	if leader != -1:
		engine.winner = leader
		on_game_won(leader)


func quit_to_home() -> void:
	game_id += 1
	animating = false
	paused_game = false
	turn_timer_active = false
	shake = 0.0
	if dice_view:
		dice_view._rolling = false
	if pause_overlay:
		pause_overlay.visible = false
	if winner_overlay:
		winner_overlay.visible = false
	leave_online(false)
	_update_home()
	show_screen("home")


func on_game_won(winner_seat: int) -> void:
	turn_timer_active = false
	update_chips()
	refresh_roll_button()
	var profile_won: bool = winner_seat == (your_seat if mode == "online" else profile_seat)
	var reward := 0
	if profile_won and not reward_claimed:
		reward = 500 if mode == "online" else 200
		coins += reward
		wins += 1
		save_settings()
	reward_claimed = true
	winner_title.text = seat_names[winner_seat] + " Wins!"
	winner_subtitle.text = ("+%d coins  -  Balance %d" % [reward, coins]) if profile_won else "Better luck next time!"
	winner_rematch_button.text = "Rematch" if mode == "online" else "Play Again"
	if profile_won:
		vibe_toast("Zabardast jeet, king ban gaye!")
	play_sound("win" if profile_won else "lose")
	vibrate(160)
	confetti_particles.color = pcolor(winner_seat)
	confetti_particles.restart()
	winner_overlay.visible = true
	winner_overlay.modulate.a = 0.0
	var tw := create_tween()
	tw.tween_property(winner_overlay, "modulate:a", 1.0, 0.35)


# ---------------------------------------------------------------------- chat

func send_chat(text: String) -> void:
	play_sound("chat")
	if mode == "online":
		online_chat(text)
	else:
		var seat := profile_seat
		chat_log.append({"seat": seat, "name": seat_names[seat], "text": text})
		show_bubble(seat, text)
		_refresh_chat_history()
		if rng.randf() < 0.55:
			var ai_seats: Array = []
			for p in range(4):
				if seat_active[p] and seat_ai[p]:
					ai_seats.append(p)
			if not ai_seats.is_empty():
				var my_game := game_id
				await get_tree().create_timer(0.9).timeout
				if my_game != game_id:
					return
				var ai_seat: int = ai_seats[rng.randi_range(0, ai_seats.size() - 1)]
				var reply: String = (QUICK_CHAT + EMOJIS)[rng.randi_range(0, QUICK_CHAT.size() + EMOJIS.size() - 1)]
				chat_log.append({"seat": ai_seat, "name": seat_names[ai_seat], "text": reply})
				show_bubble(ai_seat, reply)
				_refresh_chat_history()


func maybe_ai_chat_bubble(_player: int) -> void:
	if rng.randf() < 0.4:
		show_bubble(profile_seat, "Oops!")


func show_bubble(seat: int, text: String) -> void:
	if seat < 0 or seat > 3:
		return
	var b: Label = bubble_labels[seat]
	b.text = text
	b.modulate.a = 1.0
	var tw := create_tween()
	tw.tween_interval(2.6)
	tw.tween_property(b, "modulate:a", 0.0, 0.5)


func _refresh_chat_history() -> void:
	var lines: Array = []
	for m in chat_log.slice(maxi(0, chat_log.size() - 7)):
		lines.append("%s: %s" % [m["name"], m["text"]])
	chat_history.text = "\n".join(lines) if not lines.is_empty() else "No messages yet"


# -------------------------------------------------------------------- online

func http_request_json(method: String, path: String, body: Dictionary, callback: Callable) -> void:
	http_queue.append({"method": method, "path": path, "body": body, "cb": callback})
	_pump_http()


func _pump_http() -> void:
	if http_busy or http_queue.is_empty():
		return
	var req: Dictionary = http_queue.pop_front()
	http_busy = true
	http.set_meta("cb", req["cb"])
	var url: String = server_url + str(req["path"])
	var headers := PackedStringArray(["Content-Type: application/json"])
	var err: int
	if req["method"] == "GET":
		err = http.request(url, headers, HTTPClient.METHOD_GET)
	else:
		err = http.request(url, headers, HTTPClient.METHOD_POST, JSON.stringify(req["body"]))
	if err != OK:
		http_busy = false
		var cb: Callable = req["cb"]
		cb.call(false, {"error": "Network error (%d)" % err})
		_pump_http()


func _on_http_completed(result: int, response_code: int, _headers: PackedStringArray, body: PackedByteArray) -> void:
	http_busy = false
	var cb: Callable = http.get_meta("cb")
	var parsed = JSON.parse_string(body.get_string_from_utf8())
	if result != HTTPRequest.RESULT_SUCCESS or typeof(parsed) != TYPE_DICTIONARY:
		cb.call(false, {"error": "Server se connect nahi ho saka"})
	elif response_code >= 400:
		cb.call(false, {"error": str(parsed.get("error", "Server error %d" % response_code))})
	else:
		cb.call(true, parsed)
	_pump_http()


func start_create_private() -> void:
	show_coming_soon()
	return


func start_quick_join() -> void:
	show_coming_soon()
	return


func start_join_room(_code: String) -> void:
	show_coming_soon()
	return


func leave_online(go_home := true) -> void:
	poll_timer.stop()
	room_code = ""
	player_id = ""
	your_seat = -1
	online_state = {}
	online_started = false
	if go_home:
		_update_home()
		show_screen("home")


func _on_poll_timeout() -> void:
	if room_code == "" or http_busy:
		return
	if current_screen not in ["lobby", "game"]:
		return
	http_request_json("GET", "/rooms/" + room_code + "?playerId=" + player_id, {}, func(ok: bool, data: Dictionary) -> void:
		if ok:
			apply_online_state(data, false)
	)


func online_action(action: String, token := -1) -> void:
	if room_code == "":
		return
	var body := {"playerId": player_id}
	if action == "move":
		body["token"] = token
	http_request_json("POST", "/rooms/" + room_code + "/" + action, body, func(ok: bool, data: Dictionary) -> void:
		if not ok:
			toast(str(data.get("error", "Error")))
			return
		if data.has("state"):
			apply_online_state(data["state"], false)
		else:
			apply_online_state(data, false)
		if action == "roll":
			var value := int(data.get("dice", online_state.get("dice", 0)))
			if value >= 1 and value <= 6:
				animate_dice(value)
	)


func online_chat(text: String) -> void:
	if room_code == "":
		return
	http_request_json("POST", "/rooms/" + room_code + "/chat", {"playerId": player_id, "text": text}, func(ok: bool, data: Dictionary) -> void:
		if ok and data.has("state"):
			apply_online_state(data["state"], false)
		elif not ok:
			toast(str(data.get("error", "Chat error")))
	)


func _enter_online_game() -> void:
	snap_tokens()
	update_chips()
	refresh_roll_button()
	show_screen("game")
	music_player.stop()


func apply_online_state(state: Dictionary, first: bool) -> void:
	if state.is_empty():
		return
	var was_started := online_started
	var prev_tokens: Array = []
	for p in range(4):
		prev_tokens.append(display_tokens[p].duplicate())
	online_state = state
	online_started = bool(state.get("started", false))
	your_seat = int(state.get("yourSeat", your_seat))
	profile_seat = your_seat
	var players: Array = state.get("players", [])
	for i in range(mini(4, players.size())):
		var pl: Dictionary = players[i]
		var nm := str(pl.get("name", ""))
		seat_names[i] = nm if nm != "" else COLOR_NAMES[i]
		seat_ai[i] = str(pl.get("type", "")) == "ai"
		seat_active[i] = true
	var tokens_data: Array = state.get("tokens", [])
	for p in range(mini(4, tokens_data.size())):
		for t in range(mini(4, tokens_data[p].size())):
			display_tokens[p][t] = int(tokens_data[p][t])
	var dice_value := int(state.get("dice", 0))
	if dice_value >= 1 and dice_value <= 6 and dice_view:
		dice_view.set_face(dice_value)
	var chat: Array = state.get("chat", [])
	for m in chat:
		var mid := int(m.get("id", 0))
		if mid > last_chat_id:
			last_chat_id = mid
			if not first:
				chat_log.append({"seat": int(m.get("seat", 0)), "name": str(m.get("name", "")), "text": str(m.get("text", ""))})
				show_bubble(int(m.get("seat", 0)), str(m.get("text", "")))
				play_sound("chat")
	_refresh_chat_history()
	lobby_code_label.text = room_code
	var lines: Array = []
	for i in range(mini(4, players.size())):
		var pl2: Dictionary = players[i]
		var icon := "[H]" if str(pl2.get("type", "")) == "human" else ("[AI]" if str(pl2.get("type", "")) == "ai" else "[...]")
		var host_mark := " (Host)" if int(state.get("hostSeat", -1)) == i else ""
		var you_mark := " (You)" if i == your_seat else ""
		lines.append("%s %s — %s%s%s" % [icon, COLOR_NAMES[i], seat_names[i], host_mark, you_mark])
	lobby_players_label.text = "\n\n".join(lines)
	var is_host: bool = int(state.get("hostSeat", -1)) == your_seat
	lobby_start_button.visible = is_host and not online_started
	lobby_status_label.text = "Host Start dabaye, khaali seats computer khelega" if is_host else "Host ke start karne ka intezaar..."
	if online_started and not was_started and current_screen == "lobby":
		snap_tokens()
		_enter_online_game()
	elif not online_started and was_started and current_screen == "game":
		winner_overlay.visible = false
		reward_claimed = false
		snap_tokens()
		show_screen("lobby")
	if online_started and not first and current_screen == "game" and not animating:
		var moved: Array = []
		for p in range(4):
			for t in range(4):
				if int(prev_tokens[p][t]) != int(display_tokens[p][t]):
					moved.append([p, t, int(prev_tokens[p][t]), int(display_tokens[p][t])])
		var forward: Array = moved.filter(func(m: Array) -> bool: return m[3] > m[2] or (m[2] == -1 and m[3] == 0))
		if forward.size() == 1:
			var m: Array = forward[0]
			for other in moved:
				if other != m:
					token_pos[other[0]][other[1]] = token_px(other[0], other[1], display_tokens[other[0]][other[1]])
					burst_particles(token_px(m[0], m[1], m[3]), pcolor(m[0]))
					play_sound("capture")
					shake = 7.0
			animate_token_steps(m[0], m[1], m[2], m[3])
		else:
			snap_tokens()
	else:
		snap_tokens()
	var log: Array = state.get("log", [])
	if online_started:
		if current_winner() != -1:
			set_message(seat_names[current_winner()] + " wins!")
		elif current_turn() == your_seat and str(state.get("phase", "")) == "roll":
			set_message("Your turn — tap 3D dice tray to roll!")
		elif current_turn() == your_seat and str(state.get("phase", "")) == "move":
			set_message("Your turn — glowing pawn tap karein")
		elif not log.is_empty():
			set_message(str(log[log.size() - 1]))
	update_chips()
	refresh_roll_button()
	if online_started and current_winner() != -1 and not winner_overlay.visible:
		on_game_won(current_winner())
