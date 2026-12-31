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
var environment_nodes: Array[Dictionary] = []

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
	_animate_environment(delta)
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
			cast_input.text = "\\n".join(cast_lines)
			dialogue_input.text = "\\n".join(dialogue_lines_input)
			_apply_story_environment()
			_build_story()
			return
		push_error("ZHALIN_STORY_JSON is invalid; refusing to render the built-in sample.")
		get_tree().quit(2)
		return
	title_input.text = "Sepeda, Vespa Tua, dan Makan Siang"
	story_description = title_input.text
	_apply_story_environment()
	cast_input.text = "Ayah\\nZhafran\\nLintang"
	dialogue_input.text = "Zhafran: Yah, ayo kita bersepeda!\\nLintang: Aku ikut Ayah!\\nAyah: Baik, kita berangkat bersama.\\nZhafran: Lihat, Lintang! Aku bisa lebih cepat!\\nLintang: Tunggu aku, Kak!"
	_build_story()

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

	story_description = title_input.text + " " + cast_input.text + " " + dialogue_input.text
	_build_dynamic_environment()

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
	var sky := Sky.new()
	var sky_material := ProceduralSkyMaterial.new()
	sky_material.sky_top_color = Color("#397eb5")
	sky_material.sky_horizon_color = Color("#c7e5f4")
	sky_material.ground_bottom_color = Color("#344a3b")
	sky_material.ground_horizon_color = Color("#a9bdad")
	sky_material.sun_angle_max = 18.0
	sky.sky_material = sky_material
	environment.background_mode = Environment.BG_SKY
	environment.sky = sky
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	environment.ambient_light_energy = 0.9
	environment.tonemap_mode = Environment.TONE_MAPPER_FILMIC
	environment.tonemap_exposure = 1.05
	environment.tonemap_white = 6.0
	world.environment = environment
	world_environment = world
	add_child(world)
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48.0, -28.0, 0.0)
	sun.light_energy = 1.45
	sun.shadow_enabled = true
	sun.directional_shadow_mode = DirectionalLight3D.SHADOW_PARALLEL_4_SPLITS
	sun.directional_shadow_max_distance = 32.0
	add_child(sun)
	var fill := DirectionalLight3D.new()
	fill.rotation_degrees = Vector3(-22.0, 145.0, 0.0)
	fill.light_color = Color("#a9cfff")
	fill.light_energy = 0.32
	fill.shadow_enabled = false
	add_child(fill)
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
	gesture_nodes.append({"arms": arms, "legs": legs})
	_add_sphere(root, 0.34, skin, Vector3(0.0, 1.82, 0.0))
	_add_sphere(root, 0.355, hair, Vector3(0.0, 2.035, -0.015), Vector3(1.0, 0.62, 1.0))
	if is_girl:
		_add_sphere(root, 0.16, hair, Vector3(-0.30, 1.78, -0.015), Vector3(0.75, 1.35, 0.85))
		_add_sphere(root, 0.16, hair, Vector3(0.30, 1.78, -0.015), Vector3(0.75, 1.35, 0.85))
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
	material.roughness = 0.68
	material.metallic = 0.0
	material.specular_mode = BaseMaterial3D.SPECULAR_SCHLICK_GGX
	material.clearcoat_enabled = true
	material.clearcoat = 0.12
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


func _build_dynamic_environment() -> void:
	# Rebuild every prop from the current script description so scenes do not
	# inherit scenery from a previous project.
	for item in environment_nodes:
		var node: Node3D = item["node"]
		if is_instance_valid(node):
			node.queue_free()
	environment_nodes.clear()
	var text := (story_description + " " + title_input.text + " " + prompt_text()).to_lower()
	if text.contains("pantai") or text.contains("laut") or text.contains("ombak") or text.contains("pulau"):
		_add_beach_environment()
	elif text.contains("hutan") or text.contains("rimba") or text.contains("kebun") or text.contains("pohon"):
		_add_forest_environment()
	elif text.contains("kota") or text.contains("gedung") or text.contains("jalan") or text.contains("sekolah"):
		_add_city_environment()
	elif text.contains("salju") or text.contains("gunung") or text.contains("dingin"):
		_add_mountain_environment()
	elif text.contains("sawah") or text.contains("desa") or text.contains("ladang") or text.contains("rumah"):
		_add_village_environment()
	else:
		_add_generic_environment()

func prompt_text() -> String:
	return story_description

func _add_environment_mesh(mesh: Mesh, material: Material, position: Vector3, scale: Vector3 = Vector3.ONE, animated: bool = false) -> MeshInstance3D:
	var instance := MeshInstance3D.new()
	instance.mesh = mesh
	instance.material_override = material
	instance.position = position
	instance.scale = scale
	stage.add_child(instance)
	environment_nodes.append({"node": instance, "base": position, "animated": animated})
	return instance

func _add_environment_box(size: Vector3, color: Color, position: Vector3, animated: bool = false) -> MeshInstance3D:
	var mesh := BoxMesh.new()
	mesh.size = size
	return _add_environment_mesh(mesh, _material(color), position, Vector3.ONE, animated)

func _add_environment_sphere(radius: float, color: Color, position: Vector3, scale: Vector3 = Vector3.ONE, animated: bool = false) -> MeshInstance3D:
	var mesh := SphereMesh.new()
	mesh.radius = radius
	mesh.height = radius * 2.0
	return _add_environment_mesh(mesh, _material(color), position, scale, animated)

func _add_environment_cylinder(radius: float, height: float, color: Color, position: Vector3) -> MeshInstance3D:
	var mesh := CylinderMesh.new()
	mesh.top_radius = radius
	mesh.bottom_radius = radius
	mesh.height = height
	return _add_environment_mesh(mesh, _material(color), position)

func _add_beach_environment() -> void:
	_add_environment_box(Vector3(16.0, 0.12, 10.0), Color("#d9c18e"), Vector3(0, -0.12, -1.0))
	_add_environment_box(Vector3(16.0, 0.16, 2.4), Color("#278fc0"), Vector3(0, -0.08, -5.2), true)
	_add_environment_sphere(0.7, Color("#f5d66d"), Vector3(5.0, 4.0, -4.0), Vector3(1.0, 1.0, 0.25))
	for i in range(5):
		var x := -5.0 + float(i) * 2.5
		_add_environment_sphere(0.42, Color("#f1f4f2"), Vector3(x, 0.02, -4.2), Vector3(1.8, 0.12, 0.55), true)
	_add_environment_cylinder(0.16, 1.7, Color("#8d5937"), Vector3(5.2, 0.8, -2.8))
	_add_environment_sphere(0.95, Color("#3c995b"), Vector3(5.2, 1.75, -2.8), Vector3(1.2, 0.85, 1.0))

func _add_tree(position: Vector3, size: float = 1.0) -> void:
	_add_environment_cylinder(0.13 * size, 1.3 * size, Color("#765039"), position + Vector3(0, 0.65 * size, 0))
	_add_environment_sphere(0.72 * size, Color("#3f8750"), position + Vector3(0, 1.55 * size, 0), Vector3(1.0, 1.2, 1.0), true)

func _add_forest_environment() -> void:
	_add_environment_box(Vector3(16.0, 0.12, 10.0), Color("#527b4d"), Vector3(0, -0.12, -1.0))
	for i in range(9):
		var x := -6.0 + float(i) * 1.5
		var z := -3.2 if i % 2 == 0 else -5.0
		_add_tree(Vector3(x, 0.0, z), 0.8 + float(i % 3) * 0.12)
	_add_environment_sphere(0.45, Color("#d7a84e"), Vector3(-4.2, 0.42, -1.8), Vector3(1.0, 0.35, 1.0))

func _add_city_environment() -> void:
	_add_environment_box(Vector3(16.0, 0.12, 10.0), Color("#747d86"), Vector3(0, -0.12, -1.0))
	for i in range(7):
		var x := -6.0 + float(i) * 2.0
		var h := 2.2 + float((i * 3) % 4) * 0.55
		_add_environment_box(Vector3(1.25, h, 0.8), Color("#7c91a5") if i % 2 == 0 else Color("#ad9d8a"), Vector3(x, h / 2.0, -5.0))
		for floor_index in range(2):
			_add_environment_box(Vector3(0.18, 0.22, 0.04), Color("#f4d88a"), Vector3(x - 0.25 + float(floor_index) * 0.5, 1.0 + float(floor_index) * 0.65, -4.55))

func _add_mountain_environment() -> void:
	_add_environment_box(Vector3(16.0, 0.12, 10.0), Color("#d7e2e9"), Vector3(0, -0.12, -1.0))
	for i in range(4):
		var peak := _add_environment_sphere(1.5 + float(i % 2) * 0.5, Color("#a9c2d2"), Vector3(-5.0 + float(i) * 3.2, 1.1, -5.5), Vector3(1.7, 1.8, 0.55))
		peak.rotation.z = 0.15
		_add_environment_sphere(0.85, Color("#f2f6f8"), Vector3(-5.0 + float(i) * 3.2, 2.35, -5.2), Vector3(1.8, 0.5, 0.6))

func _add_village_environment() -> void:
	_add_environment_box(Vector3(16.0, 0.12, 10.0), Color("#79a866"), Vector3(0, -0.12, -1.0))
	for i in range(8):
		var x := -6.0 + float(i) * 1.7
		_add_environment_box(Vector3(0.12, 0.45, 7.0), Color("#c9a66b"), Vector3(x, 0.08, -4.5))
	_add_environment_box(Vector3(2.2, 1.55, 1.6), Color("#e6c99b"), Vector3(5.0, 0.78, -4.0))
	var roof := _add_environment_mesh(_box_mesh(Vector3(2.7, 0.18, 2.0)), _material(Color("#985b42")), Vector3(5.0, 1.65, -4.0))
	roof.rotation.z = -0.12
	_add_tree(Vector3(-5.2, 0.0, -3.5), 0.9)

func _add_generic_environment() -> void:
	_add_environment_box(Vector3(16.0, 0.12, 10.0), Color("#8fbd82"), Vector3(0, -0.12, -1.0))
	_add_tree(Vector3(-5.0, 0.0, -4.0), 0.9)
	_add_tree(Vector3(5.0, 0.0, -4.5), 0.75)
	_add_environment_box(Vector3(2.0, 1.4, 1.5), Color("#d8b88d"), Vector3(4.0, 0.7, -4.0))

func _animate_environment(delta: float) -> void:
	for i in range(environment_nodes.size()):
		var item: Dictionary = environment_nodes[i]
		var node: Node3D = item["node"]
		if not is_instance_valid(node) or not bool(item["animated"]):
			continue
		var base: Vector3 = item["base"]
		if node.position.z < -4.0:
			node.position.y = base.y + sin(elapsed * 2.2 + float(i)) * 0.045
		else:
			node.rotation.z = sin(elapsed * 1.4 + float(i)) * 0.025
