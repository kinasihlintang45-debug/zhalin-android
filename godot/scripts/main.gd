extends Node3D

# ZHALIN 3D Story Studio prototype.
# User-defined cast and dialogue; all characters are generated per project.
# This is a real-time 3D preview, not yet an MP4 renderer.

var elapsed := 0.0
var dialogue_elapsed := 0.0
var dialogue_index := 0
var dialogue_lines: Array[Dictionary] = []
var character_roots: Array[Node3D] = []
var mouth_nodes: Array[MeshInstance3D] = []
var gesture_nodes: Array[Dictionary] = []
var speaker_indices: Dictionary = {}
var stage: Node3D
var subtitle_label: Label
var speaker_label: Label
var cast_input: TextEdit
var dialogue_input: TextEdit
var title_input: LineEdit
var world_environment: WorldEnvironment
var ground_node: MeshInstance3D
var story_description := ""

const SHIRT_COLORS := ["#477fba", "#d77c9b", "#6b9b79", "#b58a52", "#8a79bd", "#4b9da3"]

func _is_movie_render() -> bool:
	return OS.get_environment("ZHALIN_RENDER") == "1"

func _ready() -> void:
	_create_world()
	stage = Node3D.new()
	stage.name = "StoryStage"
	add_child(stage)
	_create_camera()
	_create_editor_ui()
	_load_sample()

func _process(delta: float) -> void:
	elapsed += delta
	# Movie Maker renders a deterministic 18-second 3D sample, then exits cleanly.
	if _is_movie_render() and elapsed >= 18.0:
		get_tree().quit()
		return
	if dialogue_lines.is_empty() or character_roots.is_empty():
		return
	dialogue_elapsed += delta
	var line_duration := 3.5
	if dialogue_elapsed >= line_duration:
		dialogue_elapsed = 0.0
		dialogue_index = (dialogue_index + 1) % dialogue_lines.size()
		_show_dialogue()
	var active_speaker := int(speaker_indices.get(str(dialogue_lines[dialogue_index]["speaker"]), -1))
	for i in range(character_roots.size()):
		var root := character_roots[i]
		root.position.y = sin(elapsed * 2.0 + float(i)) * 0.025
		root.rotation.y = sin(elapsed * 0.7 + float(i)) * 0.06
		var speaking := i == active_speaker
		mouth_nodes[i].scale.y = 2.7 if speaking and int(elapsed * 8.0) % 2 == 0 else 0.65
		root.scale = Vector3.ONE * (1.035 if speaking else 1.0)
		var rig: Dictionary = gesture_nodes[i]
		var arms: Array = rig["arms"]
		var legs: Array = rig["legs"]
		for arm_index in range(arms.size()):
			var arm: MeshInstance3D = arms[arm_index]
			var side := -1.0 if arm_index == 0 else 1.0
			var gesture := sin(elapsed * 5.0 + float(i)) * 0.16 if speaking else sin(elapsed * 1.6 + float(i)) * 0.025
			arm.rotation.z = side * (-0.18 + gesture)
		for leg_index in range(legs.size()):
			var leg: MeshInstance3D = legs[leg_index]
			leg.rotation.z = sin(elapsed * 2.0 + float(leg_index) + float(i)) * (0.035 if not speaking else 0.07)

func _load_sample() -> void:
	# CI and future Android handoff can provide a fresh story payload per render.
	# Never reuse a previous story's title, cast, or dialogue when a payload exists.
	var story_json := OS.get_environment("ZHALIN_STORY_JSON")
	if story_json.is_empty() and Engine.has_singleton("ZhalinStoryBridge"):
		var bridge: Object = Engine.get_singleton("ZhalinStoryBridge")
		story_json = str(bridge.getStoryJson())
	if _is_movie_render() and story_json.is_empty():
		push_error("ZHALIN_STORY_JSON is required for a render; refusing to reuse the built-in sample.")
		get_tree().quit(2)
		return
	if not story_json.is_empty():
		var parsed: Variant = JSON.parse_string(story_json)
		if parsed is Dictionary:
			var title := str(parsed.get("title", "")).strip_edges()
			var cast_data: Variant = parsed.get("cast", [])
			var dialogue_data: Variant = parsed.get("dialogue", [])
			if title.is_empty() or not cast_data is Array or not dialogue_data is Array:
				push_error("Story payload must contain a title, cast array, and dialogue array.")
				get_tree().quit(2)
				return
			title_input.text = title
			story_description = str(parsed.get("description", title)).strip_edges()
			var cast_lines := PackedStringArray()
			for character in cast_data:
				var character_name := str(character).strip_edges()
				if not character_name.is_empty() and not cast_lines.has(character_name):
					cast_lines.append(character_name)
			var dialogue_lines_input := PackedStringArray()
			for line in dialogue_data:
				var clean_line := str(line).strip_edges()
				if not clean_line.is_empty():
					dialogue_lines_input.append(clean_line)
			if cast_lines.is_empty() or dialogue_lines_input.is_empty():
				push_error("Story payload has no usable cast or dialogue; refusing to render stale sample content.")
				get_tree().quit(2)
				return
			cast_input.text = "\n".join(cast_lines)
			dialogue_input.text = "\n".join(dialogue_lines_input)
			_apply_story_environment()
			_build_story()
			_build_story_environment()
			return
		push_error("ZHALIN_STORY_JSON is invalid; refusing to render the built-in sample.")
		get_tree().quit(2)
		return
	title_input.text = "Sepeda, Vespa Tua, dan Makan Siang"
	story_description = title_input.text
	_apply_story_environment()
	cast_input.text = "Ayah\nZhafran\nLintang"
	dialogue_input.text = "Zhafran: Yah, ayo kita bersepeda!\nLintang: Aku ikut Ayah!\nAyah: Baik, kita berangkat bersama.\nZhafran: Lihat, Lintang! Aku bisa lebih cepat!\nLintang: Tunggu aku, Kak!"
	_build_story()
	_build_story_environment()

func _create_editor_ui() -> void:
	var layer := CanvasLayer.new()
	add_child(layer)
	var panel := PanelContainer.new()
	panel.anchor_left = 0.025
	panel.anchor_right = 0.39
	panel.anchor_top = 0.035
	panel.anchor_bottom = 0.70
	panel.visible = not _is_movie_render()
	layer.add_child(panel)
	var column := VBoxContainer.new()
	panel.add_child(column)
	var heading := Label.new()
	heading.text = "ZHALIN AI • STUDIO 3D"
	heading.add_theme_font_size_override("font_size", 20)
	column.add_child(heading)
	title_input = LineEdit.new()
	title_input.placeholder_text = "Judul cerita"
	column.add_child(title_input)
	var cast_label := Label.new()
	cast_label.text = "Tokoh (satu nama per baris)"
	column.add_child(cast_label)
	cast_input = TextEdit.new()
	cast_input.custom_minimum_size = Vector2(0, 90)
	cast_input.placeholder_text = "Nama tokoh 1\nNama tokoh 2"
	column.add_child(cast_input)
	var dialogue_caption := Label.new()
	dialogue_caption.text = "Dialog (Nama: kalimat)"
	column.add_child(dialogue_caption)
	dialogue_input = TextEdit.new()
	dialogue_input.custom_minimum_size = Vector2(0, 150)
	dialogue_input.placeholder_text = "Tokoh: dialog..."
	column.add_child(dialogue_input)
	var build_button := Button.new()
	build_button.text = "BUAT / PERBARUI ADEGAN 3D"
	build_button.pressed.connect(_build_story)
	column.add_child(build_button)
	var hint := Label.new()
	hint.text = "Pratinjau 3D real-time • dialog bergantian"
	hint.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	column.add_child(hint)

	var subtitle_panel := PanelContainer.new()
	subtitle_panel.anchor_left = 0.56
	subtitle_panel.anchor_right = 0.985
	subtitle_panel.anchor_top = 0.865
	subtitle_panel.anchor_bottom = 0.975
	layer.add_child(subtitle_panel)
	var subtitle_column := VBoxContainer.new()
	subtitle_panel.add_child(subtitle_column)
	speaker_label = Label.new()
	speaker_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	speaker_label.add_theme_font_size_override("font_size", 15)
	speaker_label.add_theme_color_override("font_color", Color("#245c91"))
	subtitle_column.add_child(speaker_label)
	subtitle_label = Label.new()
	subtitle_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	subtitle_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	subtitle_label.add_theme_font_size_override("font_size", 14)
	subtitle_column.add_child(subtitle_label)

func _build_story() -> void:
	for child in stage.get_children():
		child.queue_free()
	character_roots.clear()
	mouth_nodes.clear()
	gesture_nodes.clear()
	speaker_indices.clear()
	dialogue_lines.clear()
	dialogue_index = 0
	dialogue_elapsed = 0.0

	var names: Array[String] = []
	for raw_name in cast_input.text.split("\n"):
		var character_name := raw_name.strip_edges()
		if not character_name.is_empty() and not names.has(character_name):
			names.append(character_name)
	if names.is_empty():
		names.append("Tokoh Utama")
	if names.size() > 6:
		names = names.slice(0, 6)

	for i in range(names.size()):
		var x_position := (float(i) - float(names.size() - 1) / 2.0) * 1.55
		var color := Color(SHIRT_COLORS[i % SHIRT_COLORS.size()])
		_create_character(names[i], Vector3(x_position, 0.0, 0.0), color, i)

	for raw_line in dialogue_input.text.split("\n"):
		var clean_line := raw_line.strip_edges()
		var separator := clean_line.find(":")
		if separator <= 0:
			continue
		var speaker := clean_line.substr(0, separator).strip_edges()
		var words := clean_line.substr(separator + 1).strip_edges()
		if not words.is_empty():
			dialogue_lines.append({"speaker": speaker, "text": words})
	if dialogue_lines.is_empty():
		dialogue_lines.append({"speaker": names[0], "text": "Adegan 3D siap dimulai."})
	_show_dialogue()

func _show_dialogue() -> void:
	if dialogue_lines.is_empty():
		return
	var line: Dictionary = dialogue_lines[dialogue_index]
	speaker_label.text = str(line["speaker"])
	subtitle_label.text = str(line["text"])

func _create_world() -> void:
	var world := WorldEnvironment.new()
	var environment := Environment.new()
	environment.background_mode = Environment.BG_COLOR
	environment.background_color = Color("#a9d5ed")
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color("#fff0d9")
	environment.ambient_light_energy = 0.75
	world.environment = environment
	world_environment = world
	add_child(world)
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48.0, -28.0, 0.0)
	sun.light_energy = 1.25
	sun.shadow_enabled = true
	add_child(sun)
	var ground := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(16.0, 10.0)
	ground.mesh = plane
	ground.position.y = -0.06
	ground.material_override = _material(Color("#8fbd82"))
	ground_node = ground
	add_child(ground)

func _apply_story_environment() -> void:
	# Derive the 3D stage palette from the current story, never from a prior render.
	var text := story_description.to_lower()
	var sky := Color("#a9d5ed")
	var ground := Color("#8fbd82")
	if text.contains("pantai") or text.contains("laut") or text.contains("ombak") or text.contains("pulau"):
		sky = Color("#83c9ed")
		ground = Color("#d9c18e")
	elif text.contains("hutan") or text.contains("kebun") or text.contains("pepohonan") or text.contains("rimba"):
		sky = Color("#9fc9a8")
		ground = Color("#527b4d")
	elif text.contains("malam") or text.contains("bintang") or text.contains("bulan"):
		sky = Color("#172744")
		ground = Color("#34465a")
	elif text.contains("salju") or text.contains("gunung") or text.contains("dingin"):
		sky = Color("#b9d5e8")
		ground = Color("#d7e2e9")
	elif text.contains("kota") or text.contains("jalan") or text.contains("gedung"):
		sky = Color("#aab8c8")
		ground = Color("#737b83")
	if world_environment != null and world_environment.environment != null:
		world_environment.environment.background_color = sky
	if ground_node != null:
		ground_node.material_override = _material(ground)


func _build_story_environment() -> void:
	# Procedural 3D set dressing changes with each story description.
	# A stable story hash makes the same input reproducible while different
	# stories receive different prop layouts and variations.
	var rng := RandomNumberGenerator.new()
	rng.seed = abs(story_description.hash())
	var words := story_description.to_lower()
	var forest := words.contains("hutan") or words.contains("rimba") or words.contains("kebun")
	var beach := words.contains("pantai") or words.contains("laut") or words.contains("ombak")
	var city := words.contains("kota") or words.contains("gedung") or words.contains("jalan")
	var winter := words.contains("salju") or words.contains("gunung") or words.contains("dingin")
	var night := words.contains("malam") or words.contains("bintang") or words.contains("bulan")
	if forest:
		for i in range(9):
			var x := rng.randf_range(-6.0, 6.0)
			var z := rng.randf_range(-3.5, -1.5)
			var trunk_height := rng.randf_range(1.0, 1.8)
			_add_capsule(stage, 0.13, trunk_height, _material(Color("#765039")), Vector3(x, trunk_height * 0.5, z))
			var canopy := _add_sphere(stage, rng.randf_range(0.55, 0.9), _material(Color("#2f7545") if i % 2 == 0 else Color("#4a8a4e")), Vector3(x, trunk_height + 0.55, z))
			canopy.scale = Vector3(1.0, 1.15, 1.0)
	elif beach:
		for i in range(5):
			var wave := _add_mesh(stage, _box_mesh(Vector3(2.0, 0.035, 0.12)), _material(Color("#b5e5ef")), Vector3(rng.randf_range(-4.5, 4.5), 0.025, rng.randf_range(-3.7, -2.0)))
			wave.rotation.y = rng.randf_range(-0.12, 0.12)
		for i in range(4):
			var palm_x := -5.0 + float(i) * 3.2
			_add_capsule(stage, 0.11, 1.9, _material(Color("#806044")), Vector3(palm_x, 0.95, -3.2))
			for leaf in range(5):
				var angle := float(leaf) * TAU / 5.0
				var frond := _add_capsule(stage, 0.055, 1.1, _material(Color("#38834d")), Vector3(palm_x + cos(angle) * 0.42, 1.95, -3.2 + sin(angle) * 0.42))
				frond.rotation.z = cos(angle) * 0.8
	elif city:
		for i in range(7):
			var x := -5.5 + float(i) * 1.8
			var h := rng.randf_range(1.8, 4.0)
			var building := _add_mesh(stage, _box_mesh(Vector3(1.25, h, 0.8)), _material(Color("#8999aa") if i % 2 == 0 else Color("#b6a18c")), Vector3(x, h * 0.5, -4.0))
			for floor_index in range(int(h / 0.55)):
				_add_mesh(building, _box_mesh(Vector3(0.15, 0.18, 0.025)), _material(Color("#e9d68d")), Vector3(-0.35, -h * 0.35 + float(floor_index) * 0.5, 0.42))
	elif winter:
		for i in range(5):
			var x := -5.0 + float(i) * 2.5
			var mountain := _add_mesh(stage, CylinderMesh.new(), _material(Color("#e5edf2")), Vector3(x, 1.0, -4.2))
			mountain.scale = Vector3(1.5, 2.0 + rng.randf(), 1.2)
	else:
		# A different village/park layout is used for stories without a
		# recognized location keyword; the seed varies the house placement.
		var house_x := rng.randf_range(-2.2, 2.2)
		var house := _add_mesh(stage, _box_mesh(Vector3(2.1, 1.45, 1.35)), _material(Color("#e2c9a7")), Vector3(house_x, 0.73, -3.4))
		_add_mesh(house, _box_mesh(Vector3(2.35, 0.35, 1.55)), _material(Color("#914f43")), Vector3(0.0, 0.88, 0.0))
		_add_mesh(house, _box_mesh(Vector3(0.45, 0.75, 0.08)), _material(Color("#684b39")), Vector3(0.0, -0.35, 0.72))
		for i in range(4):
			var x := rng.randf_range(-6.0, 6.0)
			_add_capsule(stage, 0.09, 1.1, _material(Color("#765039")), Vector3(x, 0.55, -4.0))
			_add_sphere(stage, 0.55, _material(Color("#4b8951")), Vector3(x, 1.35, -4.0))
	if night:
		for i in range(24):
			var star := _add_sphere(stage, 0.035, _material(Color("#fff1b8")), Vector3(rng.randf_range(-7.0, 7.0), rng.randf_range(3.0, 6.0), -5.0))
			star.scale = Vector3.ONE * rng.randf_range(0.6, 1.6)

func _create_camera() -> void:
	var camera := Camera3D.new()
	camera.position = Vector3(0.0, 3.1, 9.8)
	camera.current = true
	camera.fov = 48.0
	# look_at() requires the camera to be inside the SceneTree.
	add_child(camera)
	camera.look_at(Vector3(0.0, 1.25, 0.0), Vector3.UP)

func _create_character(label: String, origin: Vector3, shirt_color: Color, index: int) -> void:
	var root := Node3D.new()
	root.position = origin
	var is_father := label.to_lower() == "ayah"
	var is_girl := label.to_lower() == "lintang"
	var is_boy := label.to_lower() == "zhafran"
	root.scale = Vector3.ONE * (1.16 if is_father else (0.82 if is_girl else (0.88 if is_boy else 1.0)))
	stage.add_child(root)
	character_roots.append(root)
	speaker_indices[label] = index
	var skin := _material(Color("#f0bd91"))
	var shirt := _material(shirt_color)
	var pants := _material(Color("#35465e"))
	var hair := _material(Color("#242329"))
	if is_girl:
		hair = _material(Color("#211d20"))
	var eye := _material(Color("#242329"))
	var mouth_mat := _material(Color("#713d3a"))
	_add_capsule(root, 0.28, 0.88, shirt, Vector3(0.0, 1.02, 0.0))
	_add_capsule(root, 0.13, 0.52, pants, Vector3(0.0, 0.55, 0.0))
	var arms: Array[MeshInstance3D] = []
	var legs: Array[MeshInstance3D] = []
	for side in [-1.0, 1.0]:
		var arm_node := _add_mesh(root, _capsule_mesh(0.095, 0.66), skin, Vector3(side * 0.36, 1.05, 0.0))
		arm_node.rotation.z = side * -0.18
		arms.append(arm_node)
		_add_sphere(root, 0.115, skin, Vector3(side * 0.39, 0.69, 0.0))
		var leg_node := _add_mesh(root, _capsule_mesh(0.125, 0.68), pants, Vector3(side * 0.16, 0.22, 0.0))
		leg_node.rotation.z = side * 0.035
		legs.append(leg_node)
		var shoe_color := Color("#403d42") if index % 2 == 0 else Color("#8a5144")
		_add_mesh(root, _box_mesh(Vector3(0.25, 0.13, 0.38)), _material(shoe_color), Vector3(side * 0.16, 0.045, 0.075))
	gesture_nodes.append({"arms": arms, "legs": legs})
	var face := _add_sphere(root, 0.34, skin, Vector3(0.0, 1.82, 0.0), Vector3(0.92 + float(index % 3) * 0.08, 1.0 + float((index + 1) % 3) * 0.045, 0.88))
	var hair_scale := Vector3(1.0, 0.62, 1.0)
	if index % 3 == 1:
		hair_scale = Vector3(1.12, 0.48, 1.05)
	elif index % 3 == 2:
		hair_scale = Vector3(0.9, 0.78, 1.08)
	_add_sphere(root, 0.355, hair, Vector3(0.0, 2.035, -0.015), hair_scale)
	if is_girl or index % 3 == 2:
		_add_sphere(root, 0.16, hair, Vector3(-0.30, 1.78, -0.015), Vector3(0.75, 1.35, 0.85))
		_add_sphere(root, 0.16, hair, Vector3(0.30, 1.78, -0.015), Vector3(0.75, 1.35, 0.85))
	if index % 3 == 1:
		_add_sphere(root, 0.12, hair, Vector3(0.0, 2.12, -0.29), Vector3(1.0, 0.8, 1.5))
	if is_father:
		var ink := _material(Color("#30343b"))
		for side in [-1.0, 1.0]:
			for mark in range(3):
				var tattoo := _add_sphere(root, 0.035, ink, Vector3(side * (0.36 + float(mark) * 0.012), 0.91 + float(mark) * 0.10, 0.088), Vector3(1.0, 1.8, 0.35))
				tattoo.rotation.z = side * 0.25
	for side in [-1.0, 1.0]:
		_add_sphere(root, 0.047, eye, Vector3(side * 0.125, 1.86, 0.296), Vector3(1.0, 1.15, 0.45))
	_add_sphere(root, 0.045, skin, Vector3(0.0, 1.75, 0.32))
	var mouth := _add_mesh(root, _box_mesh(Vector3(0.15, 0.035, 0.025)), mouth_mat, Vector3(0.0, 1.655, 0.315))
	mouth_nodes.append(mouth)
	var name_tag := Label3D.new()
	name_tag.text = label
	name_tag.position = Vector3(0.0, 2.48, 0.0)
	name_tag.font_size = 38
	name_tag.outline_size = 7
	name_tag.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	name_tag.modulate = Color("#26384b")
	root.add_child(name_tag)

func _material(color: Color) -> StandardMaterial3D:
	var material := StandardMaterial3D.new()
	material.albedo_color = color
	material.roughness = 0.82
	return material

func _capsule_mesh(radius: float, height: float) -> CapsuleMesh:
	var mesh := CapsuleMesh.new()
	mesh.radius = radius
	mesh.height = height
	return mesh

func _box_mesh(size: Vector3) -> BoxMesh:
	var mesh := BoxMesh.new()
	mesh.size = size
	return mesh

func _add_capsule(parent: Node3D, radius: float, height: float, material: Material, position: Vector3) -> MeshInstance3D:
	return _add_mesh(parent, _capsule_mesh(radius, height), material, position)

func _add_sphere(parent: Node3D, radius: float, material: Material, position: Vector3, scale: Vector3 = Vector3.ONE) -> MeshInstance3D:
	var mesh := SphereMesh.new()
	mesh.radius = radius
	mesh.height = radius * 2.0
	return _add_mesh(parent, mesh, material, position, scale)

func _add_mesh(parent: Node3D, mesh: Mesh, material: Material, position: Vector3, scale: Vector3 = Vector3.ONE) -> MeshInstance3D:
	var instance := MeshInstance3D.new()
	instance.mesh = mesh
	instance.material_override = material
	instance.position = position
	instance.scale = scale
	parent.add_child(instance)
	return instance
