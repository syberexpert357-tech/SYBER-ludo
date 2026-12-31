extends RefCounted
class_name Ludo3D

## True 3D Godot SubViewport builders for SYBER Ludo v4.0:
## - LudoBoard3D: beveled wood/gold frame, marble tiles, recessed yard pedestals,
##   3D safe stars, central 3D royal crown, 16 lathe-sculpted 3D pawns + halos.
## - Dice3D: real 3D tumbling cube die in a leather & gold tray.
## - Hero3D: animated 3D crown + 3D pawns + 3D dice showcase on Home Lobby.
## - ShopPreview3D: renders crisp 3D thumbnails matching Shop token/dice/board items.

const LudoRules = preload("res://scripts/ludo_engine.gd")

static var _tex_cache := {}


static func load_tex(res_path: String) -> Texture2D:
	if _tex_cache.has(res_path):
		return _tex_cache[res_path]
	var tex: Texture2D = null
	if ResourceLoader.exists(res_path):
		tex = load(res_path)
	if tex == null:
		var abs_path := ProjectSettings.globalize_path(res_path)
		if FileAccess.file_exists(abs_path):
			var img := Image.load_from_file(abs_path)
			if img != null:
				tex = ImageTexture.create_from_image(img)
	_tex_cache[res_path] = tex
	return tex


static func _make_mat(color: Color, rough := 0.35, metal := 0.0, tex_path := "", uv_scale := Vector2.ONE, emit := Color.BLACK, emit_energy := 0.0, alpha := 1.0) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = color
	m.roughness = rough
	m.metallic = metal
	if tex_path != "":
		var t := load_tex(tex_path)
		if t:
			m.albedo_texture = t
			m.uv1_scale = Vector3(uv_scale.x, uv_scale.y, 1.0)
	if emit_energy > 0.0:
		m.emission_enabled = true
		m.emission = emit
		m.emission_energy_multiplier = emit_energy
	if alpha < 0.99:
		m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
		m.albedo_color.a = alpha
	return m


static func _lathe_mesh(profile: Array, segs := 28, flat_shaded := false) -> ArrayMesh:
	## Revolves a 2D profile [[radius, y], ...] around the Y axis.
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	for i in range(profile.size() - 1):
		var r0: float = profile[i][0]
		var y0: float = profile[i][1]
		var r1: float = profile[i + 1][0]
		var y1: float = profile[i + 1][1]
		for s in range(segs):
			var a0 := float(s) * TAU / segs
			var a1 := float(s + 1) * TAU / segs
			var p00 := Vector3(cos(a0) * r0, y0, sin(a0) * r0)
			var p10 := Vector3(cos(a1) * r0, y0, sin(a1) * r0)
			var p01 := Vector3(cos(a0) * r1, y1, sin(a0) * r1)
			var p11 := Vector3(cos(a1) * r1, y1, sin(a1) * r1)
			if r0 > 0.0005:
				st.add_vertex(p00)
				st.add_vertex(p01)
				st.add_vertex(p10)
			if r1 > 0.0005:
				st.add_vertex(p10)
				st.add_vertex(p01)
				st.add_vertex(p11)
	st.generate_normals()
	if flat_shaded:
		# Split indices for crisp faceted crystal look.
		var arr := st.commit_to_arrays()
		var mesh := ArrayMesh.new()
		mesh.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, arr)
		return mesh
	st.index()
	return st.commit()


static func build_pawn_body_mesh(faceted := false) -> ArrayMesh:
	var segs := 9 if faceted else 28
	var profile := [
		[0.001, 0.00], [0.35, 0.00], [0.36, 0.06], [0.31, 0.14],
		[0.25, 0.25], [0.18, 0.44], [0.145, 0.60], [0.15, 0.70],
		[0.23, 0.79], [0.255, 0.90], [0.22, 1.01], [0.13, 1.08], [0.001, 1.11],
	]
	return _lathe_mesh(profile, segs, faceted)


static func build_pawn_collar_mesh(faceted := false) -> ArrayMesh:
	var segs := 9 if faceted else 28
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	for prof in [
		[[0.34, 0.03], [0.385, 0.06], [0.385, 0.10], [0.33, 0.13]],
		[[0.145, 0.60], [0.235, 0.64], [0.235, 0.70], [0.15, 0.73]],
	]:
		for i in range(prof.size() - 1):
			var r0: float = prof[i][0]
			var y0: float = prof[i][1]
			var r1: float = prof[i + 1][0]
			var y1: float = prof[i + 1][1]
			for s in range(segs):
				var a0 := float(s) * TAU / segs
				var a1 := float(s + 1) * TAU / segs
				var p00 := Vector3(cos(a0) * r0, y0, sin(a0) * r0)
				var p10 := Vector3(cos(a1) * r0, y0, sin(a1) * r0)
				var p01 := Vector3(cos(a0) * r1, y1, sin(a0) * r1)
				var p11 := Vector3(cos(a1) * r1, y1, sin(a1) * r1)
				st.add_vertex(p00); st.add_vertex(p01); st.add_vertex(p10)
				st.add_vertex(p10); st.add_vertex(p01); st.add_vertex(p11)
	st.generate_normals()
	if not faceted:
		st.index()
	return st.commit()


static func build_extruded_poly(pts_2d: Array, height: float) -> ArrayMesh:
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	var center_top := Vector3(0, height, 0)
	var center_bot := Vector3(0, 0, 0)
	var n := pts_2d.size()
	for i in range(n):
		var a: Vector2 = pts_2d[i]
		var b: Vector2 = pts_2d[(i + 1) % n]
		var at := Vector3(a.x, height, a.y)
		var bt := Vector3(b.x, height, b.y)
		var ab := Vector3(a.x, 0, a.y)
		var bb := Vector3(b.x, 0, b.y)
		# Top cap
		st.add_vertex(center_top); st.add_vertex(at); st.add_vertex(bt)
		# Bottom cap
		st.add_vertex(center_bot); st.add_vertex(bb); st.add_vertex(ab)
		# Side wall
		st.add_vertex(ab); st.add_vertex(bb); st.add_vertex(at)
		st.add_vertex(at); st.add_vertex(bb); st.add_vertex(bt)
	st.generate_normals()
	return st.commit()


static func build_star_mesh(outer_r := 0.34, inner_r := 0.15, height := 0.06) -> ArrayMesh:
	var pts: Array = []
	for i in range(10):
		var a := -PI / 2.0 + i * PI / 5.0
		var r := outer_r if i % 2 == 0 else inner_r
		pts.append(Vector2(cos(a) * r, sin(a) * r))
	return build_extruded_poly(pts, height)


static func build_crown_node(scale_val := 1.0) -> Node3D:
	var root := Node3D.new()
	root.scale = Vector3.ONE * scale_val
	var gold_mat := _make_mat(Color(1.0, 0.86, 0.38), 0.18, 0.88, "res://assets/textures/gold.png")
	var ruby_mat := _make_mat(Color(0.95, 0.10, 0.25), 0.08, 0.15, "", Vector2.ONE, Color(0.95, 0.10, 0.25), 0.35)

	# Base band ring
	var band := MeshInstance3D.new()
	var cyl := CylinderMesh.new()
	cyl.top_radius = 0.56
	cyl.bottom_radius = 0.50
	cyl.height = 0.22
	cyl.radial_segments = 24
	band.mesh = cyl
	band.position = Vector3(0, 0.11, 0)
	band.material_override = gold_mat
	root.add_child(band)

	# 6 Crown prongs + pearl orbs
	for i in range(6):
		var a := i * TAU / 6.0
		var prong := MeshInstance3D.new()
		var cone := CylinderMesh.new()
		cone.top_radius = 0.04
		cone.bottom_radius = 0.16
		cone.height = 0.42
		cone.radial_segments = 10
		prong.mesh = cone
		prong.position = Vector3(cos(a) * 0.48, 0.36, sin(a) * 0.48)
		prong.rotation = Vector3(-sin(a) * 0.22, 0, cos(a) * 0.22)
		prong.material_override = gold_mat
		root.add_child(prong)

		var tip := MeshInstance3D.new()
		var sph := SphereMesh.new()
		sph.radius = 0.075
		sph.height = 0.15
		tip.mesh = sph
		tip.position = Vector3(cos(a) * 0.55, 0.58, sin(a) * 0.55)
		tip.material_override = gold_mat
		root.add_child(tip)

	# Center ruby dome
	var gem := MeshInstance3D.new()
	var gmesh := SphereMesh.new()
	gmesh.radius = 0.24
	gmesh.height = 0.32
	gem.mesh = gmesh
	gem.position = Vector3(0, 0.26, 0)
	gem.material_override = ruby_mat
	root.add_child(gem)
	return root


static func build_dice_cube(style: String) -> Node3D:
	var root := Node3D.new()
	var core_col := Color(0.96, 0.94, 0.89)
	var rough := 0.20
	var metal := 0.05
	var emit := Color.BLACK
	var emit_e := 0.0
	if style == "obsidian":
		core_col = Color(0.08, 0.08, 0.11)
		rough = 0.25
		metal = 0.25
	elif style == "neon":
		core_col = Color(0.05, 0.09, 0.22)
		rough = 0.16
		metal = 0.35
		emit = Color(0.13, 0.83, 0.93)
		emit_e = 0.35

	var core := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = Vector3(0.96, 0.96, 0.96)
	core.mesh = bm
	core.material_override = _make_mat(core_col, rough, metal, "", Vector2.ONE, emit, emit_e)
	root.add_child(core)

	# 6 distinct face quads (1=+Y, 6=-Y, 2=+Z, 5=-Z, 3=+X, 4=-X).
	var face_defs := [
		[1, Vector3(0, 0.49, 0), Vector3(-90, 0, 0)],
		[6, Vector3(0, -0.49, 0), Vector3(90, 0, 0)],
		[2, Vector3(0, 0, 0.49), Vector3(0, 0, 0)],
		[5, Vector3(0, 0, -0.49), Vector3(0, 180, 0)],
		[3, Vector3(0.49, 0, 0), Vector3(0, 90, 0)],
		[4, Vector3(-0.49, 0, 0), Vector3(0, -90, 0)],
	]
	for fd in face_defs:
		var val: int = fd[0]
		var qm := QuadMesh.new()
		qm.size = Vector2(0.90, 0.90)
		var fnode := MeshInstance3D.new()
		fnode.mesh = qm
		fnode.position = fd[1]
		fnode.rotation_degrees = fd[2]
		var tex_path := "res://assets/textures/dice_%s_%d.png" % [style, val]
		var mat := _make_mat(Color.WHITE, 0.22, 0.08 if style != "obsidian" else 0.30, tex_path)
		if style == "neon":
			mat.emission_enabled = true
			mat.emission_texture = load_tex(tex_path)
			mat.emission_energy_multiplier = 0.45
		fnode.material_override = mat
		root.add_child(fnode)
	return root


static func dice_target_rotation(value: int) -> Vector3:
	match value:
		1: return Vector3(0, 0, 0)
		6: return Vector3(180, 0, 0)
		2: return Vector3(-90, 0, 0)
		5: return Vector3(90, 0, 0)
		3: return Vector3(0, 0, 90)
		4: return Vector3(0, 0, -90)
	return Vector3.ZERO


# ================================================================== BOARD 3D

class Board3DView:
	extends SubViewportContainer
	var game = null
	var sv: SubViewport
	var world: Node3D
	var cam: Camera3D
	var board_root: Node3D
	var pawn_nodes: Array = []    # [4][4] Node3D
	var halo_nodes: Array = []    # [4][4] MeshInstance3D
	var shadow_nodes: Array = []  # [4][4] MeshInstance3D
	var crown_nodes: Array = []   # [4][4] Node3D (for "crown" style)
	var pawn_body_smooth: ArrayMesh
	var pawn_body_facet: ArrayMesh
	var pawn_collar_smooth: ArrayMesh
	var pawn_collar_facet: ArrayMesh
	var _last_theme := ""
	var _last_style := ""
	var _built := false

	func _ready() -> void:
		stretch = true
		mouse_filter = Control.MOUSE_FILTER_STOP
		sv = SubViewport.new()
		sv.size = Vector2i(700, 700)
		sv.transparent_bg = true
		sv.msaa_3d = Viewport.MSAA_4X
		sv.own_world_3d = true
		sv.render_target_update_mode = SubViewport.UPDATE_ALWAYS
		add_child(sv)

		world = Node3D.new()
		sv.add_child(world)

		var env := WorldEnvironment.new()
		var e := Environment.new()
		e.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
		e.ambient_light_color = Color(0.76, 0.80, 0.90)
		e.ambient_light_energy = 0.44
		e.tonemap_mode = Environment.TONE_MAPPER_FILMIC
		env.environment = e
		world.add_child(env)

		var key_light := DirectionalLight3D.new()
		key_light.rotation_degrees = Vector3(-50, -34, 0)
		key_light.light_energy = 0.85
		key_light.shadow_enabled = true
		key_light.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
		key_light.shadow_bias = 0.04
		world.add_child(key_light)

		var fill := DirectionalLight3D.new()
		fill.rotation_degrees = Vector3(-38, 140, 0)
		fill.light_energy = 0.25
		fill.light_color = Color(0.86, 0.92, 1.0)
		world.add_child(fill)

		cam = Camera3D.new()
		world.add_child(cam)
		cam.fov = 39.0
		cam.look_at_from_position(Vector3(0.0, 22.8, 7.0), Vector3(0.0, -0.15, 0.35), Vector3.UP)

		pawn_body_smooth = Ludo3D.build_pawn_body_mesh(false)
		pawn_body_facet = Ludo3D.build_pawn_body_mesh(true)
		pawn_collar_smooth = Ludo3D.build_pawn_collar_mesh(false)
		pawn_collar_facet = Ludo3D.build_pawn_collar_mesh(true)

		board_root = Node3D.new()
		world.add_child(board_root)
		rebuild_board()
		_built = true

	func _gui_input(event: InputEvent) -> void:
		if game and event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
			game.on_board_tapped(event.position)

	func pawn_screen_pos(p: int, t: int) -> Vector2:
		if not _built or cam == null:
			return Vector2(-999, -999)
		var pn: Node3D = pawn_nodes[p][t]
		var wpos := pn.global_position + Vector3(0, 0.55, 0)
		return cam.unproject_position(wpos) * (size / Vector2(sv.size))

	func rebuild_board() -> void:
		if game == null:
			return
		var th: Dictionary = game.theme()
		var pcols: Array = th["player_colors"]
		_last_theme = game.theme_name
		_last_style = game.equipped_token

		for ch in board_root.get_children():
			ch.queue_free()
		pawn_nodes.clear()
		halo_nodes.clear()
		shadow_nodes.clear()
		crown_nodes.clear()

		var wood_mat := Ludo3D._make_mat(th["frame_wood"].lightened(0.24), 0.36, 0.06, "res://assets/textures/wood.png", Vector2(2, 2))
		var gold_mat := Ludo3D._make_mat(th["frame_gold"].lightened(0.10), 0.22, 0.85, "res://assets/textures/gold.png", Vector2(2, 2))
		var tile_tex := "res://assets/textures/marble_black.png" if game.theme_name == "Syber Neon" else "res://assets/textures/marble.png"
		var tile_col := Color(0.68, 0.84, 1.0) if game.theme_name == "Syber Neon" else (Color(0.90, 0.85, 0.76) if game.theme_name == "Luxury Gold" else Color(0.97, 0.95, 0.91))
		var tile_mat := Ludo3D._make_mat(tile_col, 0.26, 0.04, tile_tex)
		var grout_mat := Ludo3D._make_mat(th["frame_wood"].darkened(0.55), 0.75, 0.05)

		# 1. Outer wood frame + gold trim + base slab.
		_add_box(board_root, Vector3(16.7, 0.72, 16.7), Vector3(0, -0.36, 0), wood_mat)
		_add_box(board_root, Vector3(15.55, 0.76, 15.55), Vector3(0, -0.35, 0), gold_mat)
		_add_box(board_root, Vector3(15.10, 0.78, 15.10), Vector3(0, -0.34, 0), grout_mat)

		# 4 Raised gold corner plates with brass rivets.
		for cx in [-7.85, 7.85]:
			for cz in [-7.85, 7.85]:
				_add_box(board_root, Vector3(1.10, 0.82, 1.10), Vector3(cx, -0.32, cz), gold_mat)
				for rx in [-0.32, 0.32]:
					for rz in [-0.32, 0.32]:
						var rv := MeshInstance3D.new()
						var sm := SphereMesh.new()
						sm.radius = 0.08
						sm.height = 0.16
						rv.mesh = sm
						rv.position = Vector3(cx + rx, 0.10, cz + rz)
						rv.material_override = gold_mat
						board_root.add_child(rv)

		# 2. 4 Corner Yards (6x6) + recessed ivory inner box + 4 pedestals each.
		var base_xy := [Vector2(0, 0), Vector2(9, 0), Vector2(9, 9), Vector2(0, 9)]
		var white_mat := Ludo3D._make_mat(tile_col, 0.26, 0.02, "res://assets/textures/marble.png")
		for p in range(4):
			var pc: Color = pcols[p]
			var ymat := Ludo3D._make_mat(pc, 0.26, 0.05)
			var ydark := Ludo3D._make_mat(pc.darkened(0.32), 0.35, 0.1)
			var ox: float = base_xy[p].x + 3.0 - 7.5
			var oz: float = base_xy[p].y + 3.0 - 7.5
			_add_box(board_root, Vector3(5.86, 0.16, 5.86), Vector3(ox, 0.07, oz), ymat)
			_add_box(board_root, Vector3(4.36, 0.18, 4.36), Vector3(ox, 0.08, oz), ydark)
			_add_box(board_root, Vector3(4.12, 0.20, 4.12), Vector3(ox, 0.09, oz), white_mat)
			for t in range(4):
				var bp: Array = LudoRules.BASE_POSITIONS[p][t]
				var px: float = bp[0] - 7.5
				var pz: float = bp[1] - 7.5
				_add_cyl(board_root, 0.45, 0.06, Vector3(px, 0.17, pz), gold_mat)
				_add_cyl(board_root, 0.36, 0.07, Vector3(px, 0.175, pz), ymat)

		# 3. 52 Main track tiles + safe stars.
		var star_mesh := Ludo3D.build_star_mesh(0.32, 0.14, 0.05)
		var gold_star_mat := Ludo3D._make_mat(Color(0.96, 0.72, 0.12), 0.22, 0.75)
		var white_star_mat := Ludo3D._make_mat(Color(1.0, 1.0, 1.0), 0.24, 0.15)
		for i in range(52):
			var cell: Array = LudoRules.TRACK[i]
			var tx: float = cell[0] + 0.5 - 7.5
			var tz: float = cell[1] + 0.5 - 7.5
			var is_start := false
			var m := tile_mat
			for p in range(4):
				if i == LudoRules.START_OFFSET[p]:
					m = Ludo3D._make_mat(pcols[p], 0.24, 0.05)
					is_start = true
			_add_box(board_root, Vector3(0.90, 0.14, 0.90), Vector3(tx, 0.06, tz), m)
			if LudoRules.SAFE_CELLS.has(i):
				var smesh := MeshInstance3D.new()
				smesh.mesh = star_mesh
				smesh.position = Vector3(tx, 0.13, tz)
				smesh.material_override = white_star_mat if is_start else gold_star_mat
				board_root.add_child(smesh)

		# 4. Home columns + 3D chevrons.
		var arrow_mesh := Ludo3D.build_extruded_poly([Vector2(0.30, 0.0), Vector2(-0.20, 0.22), Vector2(-0.20, -0.22)], 0.04)
		var arrow_rots := [0.0, -90.0, 180.0, 90.0]
		for p in range(4):
			var hm := Ludo3D._make_mat(pcols[p].lightened(0.06), 0.24, 0.05)
			for cell in LudoRules.HOME_COLUMNS[p]:
				var tx: float = cell[0] + 0.5 - 7.5
				var tz: float = cell[1] + 0.5 - 7.5
				_add_box(board_root, Vector3(0.90, 0.14, 0.90), Vector3(tx, 0.06, tz), hm)
				var am := MeshInstance3D.new()
				am.mesh = arrow_mesh
				am.position = Vector3(tx, 0.135, tz)
				am.rotation_degrees.y = arrow_rots[p]
				am.material_override = white_star_mat
				board_root.add_child(am)

		# 5. Center Home (3x3): 4 beveled triangles + compact 3D royal crown.
		var tris := [
			[Vector2(-1.5, -1.5), Vector2(0, 0), Vector2(-1.5, 1.5)],
			[Vector2(-1.5, -1.5), Vector2(1.5, -1.5), Vector2(0, 0)],
			[Vector2(1.5, -1.5), Vector2(1.5, 1.5), Vector2(0, 0)],
			[Vector2(-1.5, 1.5), Vector2(0, 0), Vector2(1.5, 1.5)],
		]
		for p in range(4):
			var tm := MeshInstance3D.new()
			tm.mesh = Ludo3D.build_extruded_poly(tris[p], 0.14)
			tm.position = Vector3(0, 0.005, 0)
			tm.material_override = Ludo3D._make_mat(pcols[p], 0.24, 0.08)
			board_root.add_child(tm)
		var badge := _add_cyl(board_root, 0.46, 0.08, Vector3(0, 0.14, 0), gold_mat)
		badge.name = "CenterBadge"
		var crown := Ludo3D.build_crown_node(0.54)
		crown.position = Vector3(0, 0.19, 0)
		crown.rotation_degrees.x = 18.0
		crown.scale = Vector3(0.54, 0.72, 0.54)
		board_root.add_child(crown)

		# 6. 16 Sculpted 3D Pawns + halos + ground contact shadows.
		var style: String = game.equipped_token
		var faceted: bool = style == "crystal"
		var halo_mesh := TorusMesh.new()
		halo_mesh.inner_radius = 0.34
		halo_mesh.outer_radius = 0.46
		halo_mesh.rings = 24
		halo_mesh.ring_segments = 12
		var halo_mat := Ludo3D._make_mat(Color(1.0, 0.86, 0.22), 0.15, 0.8, "", Vector2.ONE, Color(1.0, 0.82, 0.15), 1.1)

		var sh_mesh := CylinderMesh.new()
		sh_mesh.top_radius = 0.36
		sh_mesh.bottom_radius = 0.36
		sh_mesh.height = 0.015
		var sh_mat := Ludo3D._make_mat(Color(0, 0, 0, 0.36), 0.9, 0.0, "", Vector2.ONE, Color.BLACK, 0.0, 0.36)

		for p in range(4):
			var prow: Array = []
			var hrow: Array = []
			var srow: Array = []
			var crow: Array = []
			var pc: Color = pcols[p]
			var body_mat: StandardMaterial3D
			var collar_mat: StandardMaterial3D
			if style == "crystal":
				body_mat = Ludo3D._make_mat(pc.lightened(0.35), 0.05, 0.15, "", Vector2.ONE, pc, 0.22, 0.86)
				collar_mat = Ludo3D._make_mat(Color(0.95, 0.86, 0.78), 0.16, 0.90)
			elif style == "neon":
				body_mat = Ludo3D._make_mat(pc.darkened(0.45), 0.14, 0.40, "", Vector2.ONE, pc, 0.25)
				collar_mat = Ludo3D._make_mat(Color(0.25, 0.95, 1.0), 0.10, 0.50, "", Vector2.ONE, Color(0.25, 0.95, 1.0), 1.3)
			elif style == "crown":
				body_mat = Ludo3D._make_mat(pc, 0.14, 0.10)
				collar_mat = gold_mat
			else:
				body_mat = Ludo3D._make_mat(pc, 0.12, 0.06)
				collar_mat = gold_mat

			for t in range(4):
				var holder := Node3D.new()
				board_root.add_child(holder)

				var body := MeshInstance3D.new()
				body.mesh = pawn_body_facet if faceted else pawn_body_smooth
				body.material_override = body_mat
				holder.add_child(body)

				var collar := MeshInstance3D.new()
				collar.mesh = pawn_collar_facet if faceted else pawn_collar_smooth
				collar.material_override = collar_mat
				holder.add_child(collar)

				var cr: Node3D = null
				if style == "crown":
					cr = Ludo3D.build_crown_node(0.34)
					cr.position = Vector3(0, 1.06, 0)
					holder.add_child(cr)

				var halo := MeshInstance3D.new()
				halo.mesh = halo_mesh
				halo.position = Vector3(0, 0.22, 0)
				halo.material_override = halo_mat
				halo.visible = false
				board_root.add_child(halo)

				var sh := MeshInstance3D.new()
				sh.mesh = sh_mesh
				sh.material_override = sh_mat
				board_root.add_child(sh)

				prow.append(holder)
				hrow.append(halo)
				srow.append(sh)
				crow.append(cr)
			pawn_nodes.append(prow)
			halo_nodes.append(hrow)
			shadow_nodes.append(srow)
			crown_nodes.append(crow)

	func _add_box(parent: Node3D, sz: Vector3, pos: Vector3, mat: Material) -> MeshInstance3D:
		var m := MeshInstance3D.new()
		var bm := BoxMesh.new()
		bm.size = sz
		m.mesh = bm
		m.position = pos
		m.material_override = mat
		parent.add_child(m)
		return m

	func _add_cyl(parent: Node3D, r: float, h: float, pos: Vector3, mat: Material) -> MeshInstance3D:
		var m := MeshInstance3D.new()
		var cm := CylinderMesh.new()
		cm.top_radius = r
		cm.bottom_radius = r
		cm.height = h
		cm.radial_segments = 28
		m.mesh = cm
		m.position = pos
		m.material_override = mat
		parent.add_child(m)
		return m

	func _process(_delta: float) -> void:
		if not _built or game == null or not visible:
			return
		if game.theme_name != _last_theme or game.equipped_token != _last_style:
			rebuild_board()

		var now := Time.get_ticks_msec() / 1000.0
		var movable: Array = game.current_movable()
		var turn_seat: int = game.current_turn()
		var human_move: bool = game.can_human_move()
		var scale_factor: float = 1.0 / game.CELL

		for p in range(4):
			var seat_on: bool = game.mode == "online" or game.seat_active[p]
			for t in range(4):
				var holder: Node3D = pawn_nodes[p][t]
				var halo: MeshInstance3D = halo_nodes[p][t]
				var sh: MeshInstance3D = shadow_nodes[p][t]
				holder.visible = seat_on
				sh.visible = seat_on
				halo.visible = false
				if not seat_on:
					continue

				var prog: int = game.display_tokens[p][t]
				var px2d: Vector2 = game.token_pos[p][t]
				var wx: float = px2d.x * scale_factor - 7.5
				var wz: float = px2d.y * scale_factor - 7.5
				var base_y := 0.215 if prog == -1 else 0.145
				var hop_y := float(game.token_hop_y[p][t])

				var count: int = game._stack_info(p, t, prog)[1] if prog >= 0 else 1
				var stack_sc := 1.0
				if count == 2:
					stack_sc = 0.82
				elif count >= 3:
					stack_sc = 0.70

				var is_mov: bool = human_move and p == turn_seat and movable.has(t)
				var bounce := absf(sin(now * 6.0)) * 0.18 if is_mov else 0.0
				if is_mov:
					halo.visible = true
					halo.position = Vector3(wx, base_y + 0.04, wz)
					halo.scale = Vector3.ONE * (stack_sc * (1.0 + 0.08 * sin(now * 7.0)))
					halo.rotation.y = now * 2.4

				var sq: Vector2 = game.token_squash[p][t]
				var sc: float = stack_sc * float(game.token_scale[p][t]) * 1.15
				holder.position = Vector3(wx, base_y + hop_y + bounce, wz)
				holder.scale = Vector3(sc * sq.x, sc * sq.y * 1.08, sc * sq.x)

				sh.position = Vector3(wx + 0.04, base_y - 0.005, wz + 0.04)
				sh.scale = Vector3.ONE * (stack_sc * 1.12 * (1.0 - minf(0.35, (hop_y + bounce) * 0.3)))


# ================================================================== DICE 3D

class Dice3DView:
	extends SubViewportContainer
	var game = null
	var value: int = 6
	var sv: SubViewport
	var cube: Node3D
	var tray_ring: MeshInstance3D
	var _last_style := ""
	var _rolling := false

	func _ready() -> void:
		stretch = true
		mouse_filter = Control.MOUSE_FILTER_STOP
		pivot_offset = size / 2.0

		sv = SubViewport.new()
		sv.size = Vector2i(140, 140)
		sv.transparent_bg = true
		sv.msaa_3d = Viewport.MSAA_4X
		sv.own_world_3d = true
		sv.render_target_update_mode = SubViewport.UPDATE_ALWAYS
		add_child(sv)

		var world := Node3D.new()
		sv.add_child(world)

		var env := WorldEnvironment.new()
		var e := Environment.new()
		e.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
		e.ambient_light_color = Color(0.80, 0.84, 0.94)
		e.ambient_light_energy = 0.52
		e.tonemap_mode = Environment.TONE_MAPPER_FILMIC
		env.environment = e
		world.add_child(env)

		var l1 := DirectionalLight3D.new()
		l1.rotation_degrees = Vector3(-52, -30, 0)
		l1.light_energy = 0.95
		l1.shadow_enabled = true
		world.add_child(l1)

		var cam := Camera3D.new()
		world.add_child(cam)
		cam.fov = 34.0
		cam.look_at_from_position(Vector3(0.0, 4.1, 1.35), Vector3(0.0, 0.10, 0.0), Vector3.UP)

		# 3D leather & gold dice tray base.
		var tray := MeshInstance3D.new()
		var tbox := BoxMesh.new()
		tbox.size = Vector3(1.85, 0.22, 1.85)
		tray.mesh = tbox
		tray.position = Vector3(0, -0.60, 0)
		tray.material_override = Ludo3D._make_mat(Color(0.85, 0.72, 0.58), 0.45, 0.08, "res://assets/textures/leather.png")
		world.add_child(tray)

		tray_ring = MeshInstance3D.new()
		var rbox := BoxMesh.new()
		rbox.size = Vector3(1.98, 0.16, 1.98)
		tray_ring.mesh = rbox
		tray_ring.position = Vector3(0, -0.64, 0)
		tray_ring.material_override = Ludo3D._make_mat(Color(0.98, 0.80, 0.28), 0.20, 0.85, "res://assets/textures/gold.png")
		world.add_child(tray_ring)

		cube = Node3D.new()
		world.add_child(cube)
		rebuild_cube()

	func rebuild_cube() -> void:
		if game == null or cube == null:
			return
		_last_style = game.equipped_dice
		for ch in cube.get_children():
			ch.queue_free()
		var dnode := Ludo3D.build_dice_cube(_last_style)
		cube.add_child(dnode)
		cube.rotation_degrees = Ludo3D.dice_target_rotation(value)

	func set_face(v: int) -> void:
		value = clampi(v, 1, 6)
		if cube and not _rolling:
			cube.rotation_degrees = Ludo3D.dice_target_rotation(value)
			cube.position = Vector3.ZERO
			cube.scale = Vector3.ONE

	func _process(_delta: float) -> void:
		if game == null:
			return
		if game.equipped_dice != _last_style:
			rebuild_cube()
		if tray_ring and tray_ring.material_override is StandardMaterial3D:
			var mat := tray_ring.material_override as StandardMaterial3D
			if game.can_human_roll():
				var p := 0.5 + 0.5 * sin(Time.get_ticks_msec() / 220.0)
				mat.emission_enabled = true
				mat.emission = Color(1.0, 0.82, 0.20)
				mat.emission_energy_multiplier = 0.25 + p * 0.65
			else:
				mat.emission_enabled = false

	func _gui_input(event: InputEvent) -> void:
		if game and event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
			game.on_dice_tapped()


# ================================================================== HERO 3D

class Hero3DView:
	extends SubViewportContainer
	var game = null
	var sv: SubViewport
	var crown: Node3D
	var pawns: Array = []
	var dice_l: Node3D
	var dice_r: Node3D
	var _last_theme := ""

	func _ready() -> void:
		stretch = true
		mouse_filter = Control.MOUSE_FILTER_IGNORE
		sv = SubViewport.new()
		sv.size = Vector2i(680, 300)
		sv.transparent_bg = true
		sv.msaa_3d = Viewport.MSAA_4X
		sv.own_world_3d = true
		sv.render_target_update_mode = SubViewport.UPDATE_ALWAYS
		add_child(sv)

		var world := Node3D.new()
		sv.add_child(world)

		var env := WorldEnvironment.new()
		var e := Environment.new()
		e.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
		e.ambient_light_color = Color(0.80, 0.84, 0.94)
		e.ambient_light_energy = 0.52
		e.tonemap_mode = Environment.TONE_MAPPER_FILMIC
		env.environment = e
		world.add_child(env)

		var l1 := DirectionalLight3D.new()
		l1.rotation_degrees = Vector3(-40, -28, 0)
		l1.light_energy = 0.95
		world.add_child(l1)

		var cam := Camera3D.new()
		world.add_child(cam)
		cam.fov = 38.0
		cam.look_at_from_position(Vector3(0, 1.55, 8.2), Vector3(0, 0.55, 0), Vector3.UP)

		crown = Ludo3D.build_crown_node(1.08)
		crown.position = Vector3(0, 1.48, -0.2)
		world.add_child(crown)

		dice_l = Ludo3D.build_dice_cube("ivory")
		dice_l.scale = Vector3.ONE * 0.70
		dice_l.position = Vector3(-2.45, -0.05, 0.45)
		dice_l.rotation_degrees = Vector3(24, 32, -18)
		world.add_child(dice_l)

		dice_r = Ludo3D.build_dice_cube("ivory")
		dice_r.scale = Vector3.ONE * 0.70
		dice_r.position = Vector3(2.45, -0.05, 0.45)
		dice_r.rotation_degrees = Vector3(-20, -35, 22)
		world.add_child(dice_r)

		_rebuild_pawns(world)

	func _rebuild_pawns(world: Node3D) -> void:
		for p in pawns:
			p.queue_free()
		pawns.clear()
		var pcols: Array = game.theme()["player_colors"] if game else [
			Color(0.90, 0.22, 0.27), Color(0.12, 0.66, 0.33), Color(0.96, 0.71, 0.10), Color(0.13, 0.55, 0.90)
		]
		var body_mesh := Ludo3D.build_pawn_body_mesh(false)
		var collar_mesh := Ludo3D.build_pawn_collar_mesh(false)
		var gold_mat := Ludo3D._make_mat(Color(0.98, 0.80, 0.28), 0.18, 0.88, "res://assets/textures/gold.png")
		var xs := [-2.05, -1.42, 1.42, 2.05]
		for i in range(4):
			var h := Node3D.new()
			h.position = Vector3(xs[i], -0.15, -0.35 if i in [1, 2] else 0.10)
			h.rotation_degrees = Vector3(0, 0, 14.0 if i < 2 else -14.0)
			h.scale = Vector3.ONE * 0.92
			var b := MeshInstance3D.new()
			b.mesh = body_mesh
			b.material_override = Ludo3D._make_mat(pcols[i], 0.12, 0.08)
			h.add_child(b)
			var c := MeshInstance3D.new()
			c.mesh = collar_mesh
			c.material_override = gold_mat
			h.add_child(c)
			world.add_child(h)
			pawns.append(h)
		if game:
			_last_theme = game.theme_name

	func _process(_delta: float) -> void:
		if not visible:
			return
		var now := Time.get_ticks_msec() / 1000.0
		if crown:
			crown.position.y = 1.48 + sin(now * 2.0) * 0.07
			crown.rotation.y = sin(now * 1.1) * 0.24
		if dice_l:
			dice_l.rotation_degrees = Vector3(24 + sin(now * 1.5) * 8, 32 + now * 22, -18)
		if dice_r:
			dice_r.rotation_degrees = Vector3(-20 + cos(now * 1.4) * 8, -35 - now * 20, 22)


# ============================================================ SHOP 3D PREVIEW

class ShopItem3DView:
	extends SubViewportContainer
	var game = null
	var kind := "tokens" # tokens | dice | themes
	var style_id := "classic"
	var sv: SubViewport
	var item_root: Node3D

	func _ready() -> void:
		stretch = true
		mouse_filter = Control.MOUSE_FILTER_IGNORE
		sv = SubViewport.new()
		sv.size = Vector2i(260, 150)
		sv.transparent_bg = true
		sv.msaa_3d = Viewport.MSAA_4X
		sv.own_world_3d = true
		sv.render_target_update_mode = SubViewport.UPDATE_ALWAYS
		add_child(sv)

		var world := Node3D.new()
		sv.add_child(world)

		var env := WorldEnvironment.new()
		var e := Environment.new()
		e.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
		e.ambient_light_color = Color(0.80, 0.84, 0.94)
		e.ambient_light_energy = 0.48
		e.tonemap_mode = Environment.TONE_MAPPER_FILMIC
		env.environment = e
		world.add_child(env)

		var l1 := DirectionalLight3D.new()
		l1.rotation_degrees = Vector3(-42, -32, 0)
		l1.light_energy = 0.92
		world.add_child(l1)

		var cam := Camera3D.new()
		world.add_child(cam)
		cam.fov = 34.0
		cam.look_at_from_position(Vector3(0, 1.55, 3.65), Vector3(0, 0.25, 0), Vector3.UP)

		# Lit circular pedestal.
		var ped := MeshInstance3D.new()
		var cm := CylinderMesh.new()
		cm.top_radius = 1.38
		cm.bottom_radius = 1.48
		cm.height = 0.12
		cm.radial_segments = 32
		ped.mesh = cm
		ped.position = Vector3(0, -0.06, 0)
		ped.material_override = Ludo3D._make_mat(Color(0.95, 0.78, 0.30), 0.25, 0.75, "res://assets/textures/gold.png")
		world.add_child(ped)

		item_root = Node3D.new()
		world.add_child(item_root)
		_populate()

	func _populate() -> void:
		if kind == "tokens":
			var pcols: Array = game.theme()["player_colors"] if game else [
				Color(0.90, 0.22, 0.27), Color(0.12, 0.66, 0.33), Color(0.96, 0.71, 0.10), Color(0.13, 0.55, 0.90)
			]
			var faceted := style_id == "crystal"
			var bm := Ludo3D.build_pawn_body_mesh(faceted)
			var cm := Ludo3D.build_pawn_collar_mesh(faceted)
			var gold_mat := Ludo3D._make_mat(Color(0.98, 0.80, 0.28), 0.18, 0.88, "res://assets/textures/gold.png")
			for i in range(4):
				var pc: Color = pcols[i]
				var h := Node3D.new()
				h.position = Vector3((i - 1.5) * 0.68, 0.025, 0.18 if i in [1, 2] else -0.08)
				h.scale = Vector3.ONE * 0.76
				var b := MeshInstance3D.new()
				b.mesh = bm
				if style_id == "crystal":
					b.material_override = Ludo3D._make_mat(pc.lightened(0.35), 0.05, 0.15, "", Vector2.ONE, pc, 0.22, 0.86)
				elif style_id == "neon":
					b.material_override = Ludo3D._make_mat(pc.darkened(0.45), 0.14, 0.40, "", Vector2.ONE, pc, 0.25)
				else:
					b.material_override = Ludo3D._make_mat(pc, 0.12, 0.08)
				h.add_child(b)
				var col := MeshInstance3D.new()
				col.mesh = cm
				if style_id == "neon":
					col.material_override = Ludo3D._make_mat(Color(0.25, 0.95, 1.0), 0.10, 0.50, "", Vector2.ONE, Color(0.25, 0.95, 1.0), 1.2)
				else:
					col.material_override = gold_mat
				h.add_child(col)
				if style_id == "crown":
					var cr := Ludo3D.build_crown_node(0.34)
					cr.position = Vector3(0, 1.06, 0)
					h.add_child(cr)
				item_root.add_child(h)
		elif kind == "dice":
			var d := Ludo3D.build_dice_cube(style_id)
			d.position = Vector3(0, 0.54, 0)
			d.rotation_degrees = Vector3(24, 34, -14)
			d.scale = Vector3.ONE * 0.95
			item_root.add_child(d)
		else:
			# Mini 3D board theme preview.
			var tt: Dictionary = game.THEMES[style_id]
			var f := MeshInstance3D.new()
			var fb := BoxMesh.new()
			fb.size = Vector3(1.9, 0.18, 1.9)
			f.mesh = fb
			f.position = Vector3(0, 0.18, 0)
			f.material_override = Ludo3D._make_mat(tt["frame_wood"].lightened(0.28), 0.35, 0.05, "res://assets/textures/wood.png")
			item_root.add_child(f)
			var g := MeshInstance3D.new()
			var gb := BoxMesh.new()
			gb.size = Vector3(1.7, 0.20, 1.7)
			g.mesh = gb
			g.position = Vector3(0, 0.19, 0)
			g.material_override = Ludo3D._make_mat(tt["frame_gold"], 0.20, 0.85, "res://assets/textures/gold.png")
			item_root.add_child(g)
			var pcols: Array = tt["player_colors"]
			var qs := [Vector2(-0.4, -0.4), Vector2(0.4, -0.4), Vector2(0.4, 0.4), Vector2(-0.4, 0.4)]
			for i in range(4):
				var q := MeshInstance3D.new()
				var qb := BoxMesh.new()
				qb.size = Vector3(0.68, 0.24, 0.68)
				q.mesh = qb
				q.position = Vector3(qs[i].x, 0.20, qs[i].y)
				q.material_override = Ludo3D._make_mat(pcols[i], 0.20, 0.05)
				item_root.add_child(q)
			item_root.rotation_degrees = Vector3(18, 22, 0)

	func _process(delta: float) -> void:
		if visible and item_root:
			item_root.rotation.y += delta * 0.65
