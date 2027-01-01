# Android AAR integration validation: this project is exported and packaged into app/libs by CI.
extends Node3D

# ZHALIN 3D Story Studio prototype.
# User-defined cast and dialogue; all characters are generated per project.
# This is a real-time 3D preview, not yet an MP4 renderer.
# Android MainActivity hosts this scene through GodotFragment/GodotHost and supplies title, story, cast and dialogue arguments.

var elapsed := 0.0
var dialogue_elapsed := 0.0
var scene_elapsed := 0.0
var active_scene_index := 0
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
var story_input: TextEdit
var title_input: LineEdit
var scene_plan: Array[Dictionary] = []
var environment_root: Node3D
var world_environment: WorldEnvironment

const SHIRT_COLORS := ["#477fba", "#d77c9b", "#6b9b79", "#b58a52", "#8a79bd", "#4b9da3"]

func _is_movie_render() -> bool:
	return OS.get_environment("ZHALIN_RENDER") == "1"

func _ready() -> void:
	_create_world()
	stage = Node3D.new()
	stage.name = "StoryStage"
	add_child(stage)
	environment_root = Node3D.new()
	environment_root.name = "StoryEnvironment"
	stage.add_child(environment_root)
	_create_camera()
	_create_editor_ui()
	_load_launch_inputs()
	if not story_input.text.strip_edges().is_empty() or not dialogue_input.text.strip_edges().is_empty():
		_build_story()

func _process(delta: float) -> void:
	elapsed += delta
	# Movie Maker renders a deterministic 18-second 3D sample, then exits cleanly.
	if _is_movie_render() and elapsed >= 18.0:
		get_tree().quit()
		return
	if character_roots.is_empty():
		return
	var active_speaker := -1
	if not dialogue_lines.is_empty():
		dialogue_elapsed += delta
		if dialogue_elapsed >= 3.5:
			dialogue_elapsed = 0.0
			dialogue_index = (dialogue_index + 1) % dialogue_lines.size()
			_show_dialogue()
			_apply_story_scene(dialogue_index)
		active_speaker = int(speaker_indices.get(str(dialogue_lines[dialogue_index]["speaker"]), -1))
	elif scene_plan.size() > 1:
		scene_elapsed += delta
		if scene_elapsed >= 4.0:
			scene_elapsed = 0.0
			_apply_story_scene(int(elapsed / 4.0) % scene_plan.size())
	var current_action := "idle"
	if not scene_plan.is_empty():
		current_action = str(scene_plan[active_scene_index].get("action", "idle"))
	for i in range(character_roots.size()):
		var root := character_roots[i]
		var base_x := float(root.get_meta("base_x", root.position.x))
		var moving := current_action == "walk" or current_action == "search"
		if bool(root.get_meta("is_animal", false)):
			root.position.x = base_x + sin(elapsed * 1.35 + float(i)) * 0.58 if moving else base_x
			root.position.y = abs(sin(elapsed * 3.4 + float(i))) * 0.32 if current_action == "play" else sin(elapsed * 2.8 + float(i)) * 0.035
			root.rotation.y = sin(elapsed * 0.9 + float(i)) * 0.10
			var animal_legs: Array = gesture_nodes[i]["legs"]
			for leg_index in range(animal_legs.size()):
				var animal_leg: MeshInstance3D = animal_legs[leg_index]
				animal_leg.rotation.z = sin(elapsed * (6.0 if moving else 3.0) + float(leg_index)) * (0.52 if moving else 0.12)
			var animal_tail: MeshInstance3D = gesture_nodes[i]["tail"]
			animal_tail.rotation.x = sin(elapsed * 3.0) * 0.24
			continue
		root.position.x = base_x + sin(elapsed * 1.25 + float(i)) * 0.52 if moving else base_x
		root.position.y = -0.32 if current_action == "sit" else (abs(sin(elapsed * 3.2 + float(i))) * 0.28 if current_action == "play" else sin(elapsed * 2.0 + float(i)) * 0.025)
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
			arm.rotation.z = side * (-0.18 + gesture + (0.28 if current_action == "celebrate" else 0.0))
		for leg_index in range(legs.size()):
			var leg: MeshInstance3D = legs[leg_index]
			leg.rotation.z = sin(elapsed * (5.5 if moving else 2.0) + float(leg_index) + float(i)) * (0.42 if moving else (0.035 if not speaking else 0.07))

func _load_launch_inputs() -> void:
	# Android GodotHost contract supplied by MainActivity:
	# --title <name> --story <text> --cast <newline-separated names> --dialogue <lines>
	var args := OS.get_cmdline_user_args()
	var i := 0
	while i < args.size():
		var key := args[i]
		if i + 1 < args.size():
			var value := args[i + 1]
			if key == "--title":
				title_input.text = value
			elif key == "--story":
				story_input.text = value
			elif key == "--cast":
				cast_input.text = value.replace("|", "\\n")
			elif key == "--dialogue":
				dialogue_input.text = value.replace("|", "\\n")
			i += 2
		else:
			i += 1


func _create_editor_ui() -> void:
	var layer := CanvasLayer.new()
	add_child(layer)
	var panel := PanelContainer.new()
	panel.anchor_left = 0.02
	panel.anchor_right = 0.37
	panel.anchor_top = 0.025
	panel.anchor_bottom = 0.975
	panel.offset_left = 0
	panel.offset_right = 0
	panel.offset_top = 0
	panel.offset_bottom = 0
	panel.visible = not _is_movie_render()
	layer.add_child(panel)

	var outer := VBoxContainer.new()
	outer.add_theme_constant_override("separation", 8)
	panel.add_child(outer)

	var heading := Label.new()
	heading.text = "ZHALIN AI • STUDIO 3D"
	heading.add_theme_font_size_override("font_size", 20)
	outer.add_child(heading)

	# Keep the editor fields scrollable so the action buttons remain visible
	# on short Android screens instead of being clipped below the panel.
	var scroll := ScrollContainer.new()
	scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	scroll.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	outer.add_child(scroll)

	var fields := VBoxContainer.new()
	fields.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	fields.add_theme_constant_override("separation", 5)
	scroll.add_child(fields)

	title_input = LineEdit.new()
	title_input.placeholder_text = "Judul cerita"
	fields.add_child(title_input)

	var story_header := HBoxContainer.new()
	fields.add_child(story_header)
	var story_caption := Label.new()
	story_caption.text = "Naskah cerita lengkap"
	story_caption.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	story_header.add_child(story_caption)
	var paste_story := Button.new()
	paste_story.text = "TEMPEL"
	paste_story.pressed.connect(_paste_clipboard_to_story)
	story_header.add_child(paste_story)

	story_input = TextEdit.new()
	story_input.custom_minimum_size = Vector2(0, 145)
	story_input.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	story_input.placeholder_text = "Tempel atau tulis seluruh prompt/naskah di sini. Adegan dibuat dari isi teks."
	story_input.wrap_mode = TextEdit.LINE_WRAPPING_BOUNDARY
	fields.add_child(story_input)

	var cast_header := HBoxContainer.new()
	fields.add_child(cast_header)
	var cast_label := Label.new()
	cast_label.text = "Tokoh (satu nama per baris)"
	cast_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	cast_header.add_child(cast_label)
	var paste_cast := Button.new()
	paste_cast.text = "TEMPEL"
	paste_cast.pressed.connect(_paste_clipboard_to_cast)
	cast_header.add_child(paste_cast)

	cast_input = TextEdit.new()
	cast_input.custom_minimum_size = Vector2(0, 75)
	cast_input.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	cast_input.placeholder_text = "Nama tokoh 1\nNama tokoh 2"
	cast_input.wrap_mode = TextEdit.LINE_WRAPPING_BOUNDARY
	fields.add_child(cast_input)

	var dialogue_header := HBoxContainer.new()
	fields.add_child(dialogue_header)
	var dialogue_caption := Label.new()
	dialogue_caption.text = "Dialog (Nama: kalimat)"
	dialogue_caption.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	dialogue_header.add_child(dialogue_caption)
	var paste_dialogue := Button.new()
	paste_dialogue.text = "TEMPEL"
	paste_dialogue.pressed.connect(_paste_clipboard_to_dialogue)
	dialogue_header.add_child(paste_dialogue)

	dialogue_input = TextEdit.new()
	dialogue_input.custom_minimum_size = Vector2(0, 105)
	dialogue_input.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	dialogue_input.placeholder_text = "Rudi: Indah sekali taman ini!"
	dialogue_input.wrap_mode = TextEdit.LINE_WRAPPING_BOUNDARY
	fields.add_child(dialogue_input)

	var action_row := HBoxContainer.new()
	outer.add_child(action_row)
	var paste_all := Button.new()
	paste_all.text = "TEMPEL PROMPT"
	paste_all.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	paste_all.pressed.connect(_paste_clipboard_to_story)
	action_row.add_child(paste_all)
	var build_button := Button.new()
	build_button.text = "BUAT ADEGAN 3D"
	build_button.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	build_button.pressed.connect(_build_story)
	action_row.add_child(build_button)

	var hint := Label.new()
	hint.text = "Tempel prompt ke Naskah, lalu tekan BUAT ADEGAN 3D. Pratinjau real-time."
	hint.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	outer.add_child(hint)

	var subtitle_panel := PanelContainer.new()
	subtitle_panel.anchor_left = 0.49
	subtitle_panel.anchor_right = 0.98
	subtitle_panel.anchor_top = 0.80
	subtitle_panel.anchor_bottom = 0.97
	layer.add_child(subtitle_panel)
	var subtitle_column := VBoxContainer.new()
	subtitle_panel.add_child(subtitle_column)
	speaker_label = Label.new()
	speaker_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	speaker_label.add_theme_font_size_override("font_size", 20)
	speaker_label.add_theme_color_override("font_color", Color("#245c91"))
	subtitle_column.add_child(speaker_label)
	subtitle_label = Label.new()
	subtitle_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	subtitle_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	subtitle_label.add_theme_font_size_override("font_size", 18)
	subtitle_column.add_child(subtitle_label)


func _paste_clipboard_to_story() -> void:
	var pasted := DisplayServer.clipboard_get()
	if pasted.strip_edges().is_empty():
		story_input.grab_focus()
		return
	story_input.text = pasted
	story_input.grab_focus()
	story_input.set_caret_line(story_input.get_line_count() - 1)


func _paste_clipboard_to_cast() -> void:
	var pasted := DisplayServer.clipboard_get()
	if pasted.strip_edges().is_empty():
		cast_input.grab_focus()
		return
	cast_input.text = pasted
	cast_input.grab_focus()
	cast_input.set_caret_line(cast_input.get_line_count() - 1)


func _paste_clipboard_to_dialogue() -> void:
	var pasted := DisplayServer.clipboard_get()
	if pasted.strip_edges().is_empty():
		dialogue_input.grab_focus()
		return
	dialogue_input.text = pasted
	dialogue_input.grab_focus()
	dialogue_input.set_caret_line(dialogue_input.get_line_count() - 1)

func _build_story() -> void:
	for child in stage.get_children():
		if child != environment_root:
			child.queue_free()
	for child in environment_root.get_children():
		child.queue_free()
	character_roots.clear()
	mouth_nodes.clear()
	gesture_nodes.clear()
	speaker_indices.clear()
	dialogue_lines.clear()
	dialogue_index = 0
	dialogue_elapsed = 0.0
	scene_elapsed = 0.0
	var plan := StoryPlanner.build_plan(story_input.text, cast_input.text, dialogue_input.text)
	scene_plan = plan.get("scenes", [])
	_apply_story_scene(0)

	var names: Array[String] = []
	for raw_name in cast_input.text.split("\n"):
		var character_name := raw_name.strip_edges()
		if not character_name.is_empty() and not names.has(character_name):
			names.append(character_name)
	if names.is_empty():
		names = _infer_cast_from_story(story_input.text)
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
	if dialogue_lines.is_empty() and not scene_plan.is_empty():
		for beat in scene_plan:
			dialogue_lines.append({"speaker": names[0], "text": str(beat.get("text", ""))})
	if dialogue_lines.is_empty():
		speaker_label.text = ""
		subtitle_label.text = ""
	else:
		_show_dialogue()

func _infer_cast_from_story(story: String) -> Array[String]:
	var lower := story.to_lower()
	var inferred: Array[String] = []
	var species := [
		["kucing", "Kucing Oren"], ["cat", "Kucing Oren"],
		["anjing", "Anjing"], ["dog", "Anjing"],
		["burung", "Burung"], ["bird", "Burung"],
		["kelinci", "Kelinci"], ["rabbit", "Kelinci"],
		["kuda", "Kuda"], ["horse", "Kuda"],
		["sapi", "Sapi"], ["cow", "Sapi"],
		["gajah", "Gajah"], ["elephant", "Gajah"],
		["kupu-kupu", "Kupu-kupu"], ["butterfly", "Kupu-kupu"],
		["ikan", "Ikan"], ["fish", "Ikan"]
	]
	for pair in species:
		if lower.contains(str(pair[0])) and not inferred.has(str(pair[1])):
			inferred.append(str(pair[1]))
	if lower.contains("anak") or lower.contains("ayah") or lower.contains("ibu") or lower.contains("manusia") or lower.contains("orang") or lower.contains("pria") or lower.contains("wanita") or lower.contains("petani") or lower.contains("guru"):
		inferred.append("Tokoh Manusia")
	return inferred

func _is_animal_name(label: String) -> bool:
	var lower := label.to_lower()
	for word in ["kucing", "cat", "anjing", "dog", "burung", "bird", "kelinci", "rabbit", "kuda", "horse", "sapi", "cow", "gajah", "elephant", "kupu-kupu", "butterfly", "ikan", "fish"]:
		if lower.contains(word):
			return true
	return false

func _create_animal(label: String, origin: Vector3, index: int) -> void:
	var lower := label.to_lower()
	if lower.contains("kucing") or lower.contains("cat"):
		_create_cat(label, origin, index)
		return
	var root := Node3D.new()
	root.position = origin
	root.set_meta("base_x", origin.x)
	root.set_meta("is_animal", true)
	stage.add_child(root)
	character_roots.append(root)
	mouth_nodes.append(null)
	speaker_indices[label] = index
	var bird := lower.contains("burung") or lower.contains("bird")
	var butterfly := lower.contains("kupu-kupu") or lower.contains("butterfly")
	var orange := _material(Color("#e98728") if lower.contains("kuda") else Color("#a87545"))
	var cream := _material(Color("#f4e2bd"))
	var dark := _material(Color("#302820"))
	if butterfly:
		_add_capsule(root, 0.055, 0.65, dark, Vector3(0.0, 0.72, 0.0))
		_add_sphere(root, 0.25, _material(Color("#e7a4d4")), Vector3(-0.22, 0.78, 0.0), Vector3(1.0, 1.45, 0.18))
		_add_sphere(root, 0.25, _material(Color("#83bce8")), Vector3(0.22, 0.78, 0.0), Vector3(1.0, 1.45, 0.18))
	elif bird:
		_add_sphere(root, 0.34, orange, Vector3(0.0, 0.65, 0.0), Vector3(1.25, 0.85, 0.85))
		_add_sphere(root, 0.23, orange, Vector3(0.30, 0.91, 0.0))
		_add_mesh(root, _box_mesh(Vector3(0.20, 0.12, 0.18)), _material(Color("#e6a43b")), Vector3(0.51, 0.88, 0.12))
		_add_sphere(root, 0.18, _material(Color("#d18a35")), Vector3(-0.10, 0.72, 0.0), Vector3(0.30, 1.2, 0.65))
	else:
		_add_sphere(root, 0.43, orange, Vector3(0.0, 0.62, 0.0), Vector3(1.35, 0.85, 0.82))
		_add_sphere(root, 0.30, orange, Vector3(0.42, 0.95, 0.0))
		_add_sphere(root, 0.12, cream, Vector3(0.52, 0.86, 0.24), Vector3(1.2, 0.7, 0.5))
		if lower.contains("anjing") or lower.contains("dog"):
			for side in [-1.0, 1.0]:
				_add_sphere(root, 0.14, dark, Vector3(0.42 + side * 0.20, 1.13, -0.04), Vector3(0.7, 1.5, 0.6))
		elif lower.contains("kelinci") or lower.contains("rabbit"):
			for side in [-1.0, 1.0]:
				_add_capsule(root, 0.07, 0.48, orange, Vector3(0.42 + side * 0.13, 1.30, 0.0))
		elif lower.contains("gajah") or lower.contains("elephant"):
			_add_capsule(root, 0.09, 0.48, orange, Vector3(0.70, 0.66, 0.18))
	var legs: Array[MeshInstance3D] = []
	if not bird and not butterfly:
		for side in [-1.0, 1.0]:
			for depth in [-1.0, 1.0]:
				var leg := _add_capsule(root, 0.075, 0.38, orange, Vector3(side * 0.27, 0.22, depth * 0.20))
				legs.append(leg)
	var tail := _add_capsule(root, 0.045, 0.42, orange, Vector3(-0.48, 0.82, -0.02))
	gesture_nodes.append({"arms": [], "legs": legs, "tail": tail})
	var tag := Label3D.new()
	tag.text = label
	tag.position = Vector3(0.0, 1.55, 0.0)
	tag.font_size = 32
	tag.outline_size = 6
	tag.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	root.add_child(tag)

func _show_dialogue() -> void:
	if dialogue_lines.is_empty():
		return
	var line: Dictionary = dialogue_lines[dialogue_index]
	speaker_label.text = str(line["speaker"])
	subtitle_label.text = str(line["text"])

func _apply_story_scene(index: int) -> void:
	if scene_plan.is_empty() or environment_root == null:
		return
	active_scene_index = index % scene_plan.size()
	var beat: Dictionary = scene_plan[index % scene_plan.size()]
	var location := str(beat.get("location", "open"))
	var mood := str(beat.get("mood", "neutral"))
	var sky := Color("#a9d5ed")
	var ground_color := Color("#8fbd82")
	if location == "forest":
		sky = Color("#829d91"); ground_color = Color("#456b43")
	elif location == "garden":
		sky = Color("#a9d5ed"); ground_color = Color("#79b967")
	elif location == "beach":
		sky = Color("#75c9ed"); ground_color = Color("#e4ce91")
	elif location == "village":
		sky = Color("#b9d7ed"); ground_color = Color("#79a65d")
	elif location == "city":
		sky = Color("#9aaec2"); ground_color = Color("#69717c")
	elif location == "house":
		sky = Color("#d4bda5"); ground_color = Color("#92765f")
	elif location == "school":
		sky = Color("#a9c9dc"); ground_color = Color("#879b70")
	if mood == "tense":
		sky = sky.darkened(0.28)
	elif mood == "sad":
		sky = sky.darkened(0.16)
	if world_environment != null and world_environment.environment != null:
		world_environment.environment.background_color = sky
	var ground := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(16.0, 10.0)
	ground.mesh = plane
	ground.position.y = -0.055
	ground.material_override = _material(ground_color)
	environment_root.add_child(ground)
	if location == "forest" or location == "garden":
		for i in range(5 if location == "garden" else 6):
			var x := float(i - 4) * 1.65
			var trunk := MeshInstance3D.new()
			var cylinder := CylinderMesh.new()
			cylinder.top_radius = 0.12
			cylinder.bottom_radius = 0.20
			cylinder.height = 1.6
			trunk.mesh = cylinder
			trunk.position = Vector3(x, 0.8, -2.2 - float(i % 3) * 0.45)
			trunk.material_override = _material(Color("#65452f"))
			environment_root.add_child(trunk)
			var crown := MeshInstance3D.new()
			var sphere := SphereMesh.new()
			sphere.radius = 0.85
			sphere.height = 1.7
			crown.mesh = sphere
			crown.position = trunk.position + Vector3(0, 1.25, 0)
			crown.material_override = _material(Color("#356b43"))
			environment_root.add_child(crown)
	elif location == "beach":
		var water := MeshInstance3D.new()
		var water_plane := PlaneMesh.new()
		water_plane.size = Vector2(16.0, 3.0)
		water.mesh = water_plane
		water.position = Vector3(0, 0.015, -3.4)
		water.material_override = _material(Color("#258fc2"))
		environment_root.add_child(water)
	elif location == "city" or location == "village" or location == "school" or location == "house":
		for i in range(5):
			var building := MeshInstance3D.new()
			var block := BoxMesh.new()
			block.size = Vector3(1.4, 2.0 + float(i % 2), 1.2)
			building.mesh = block
			building.position = Vector3(float(i - 2) * 2.0, block.size.y * 0.5 - 0.05, -3.0)
			building.material_override = _material(Color("#c9b69b") if location != "city" else Color("#788b9f"))
			environment_root.add_child(building)


func _create_world() -> void:
	var world := WorldEnvironment.new()
	world_environment = world
	var environment := Environment.new()
	environment.background_mode = Environment.BG_COLOR
	environment.background_color = Color("#a9d5ed")
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color("#fff0d9")
	environment.ambient_light_energy = 0.75
	world.environment = environment
	add_child(world)
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48.0, -28.0, 0.0)
	sun.light_energy = 1.25
	sun.shadow_enabled = false
	add_child(sun)
	var ground := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(16.0, 10.0)
	ground.mesh = plane
	ground.position.y = -0.06
	ground.material_override = _material(Color("#8fbd82"))
	add_child(ground)

func _create_camera() -> void:
	var camera := Camera3D.new()
	camera.position = Vector3(0.0, 3.1, 9.8)
	camera.current = true
	camera.fov = 48.0
	add_child(camera)
	camera.look_at(Vector3(0.0, 1.25, 0.0), Vector3.UP)

func _create_character(label: String, origin: Vector3, shirt_color: Color, index: int) -> void:
	if _is_animal_name(label):
		_create_animal(label, origin, index)
		return
	var root := Node3D.new()
	root.position = origin
	var profile_text := (label + " " + _character_context(label, story_input.text)).to_lower()
	var is_father := label.to_lower() == "ayah"
	var is_girl := _profile_is_girl(profile_text)
	var is_boy := _profile_is_boy(profile_text)
	root.scale = Vector3.ONE * (1.12 if is_father else (0.94 if is_girl or is_boy else 1.0))
	stage.add_child(root)
	character_roots.append(root)
	speaker_indices[label] = index
	var skin := _material(_profile_skin(profile_text))
	var shirt := _material(_profile_shirt(profile_text, shirt_color))
	var pants := _material(Color("#35465e") if not is_girl else Color("#4c587a"))
	var hair := _material(_profile_hair(profile_text))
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
	# Friendly 3D cartoon proportions inspired by the supplied child-character references.
	_add_sphere(root, 0.39, skin, Vector3(0.0, 1.82, 0.0), Vector3(1.0, 1.03, 0.92))
	_add_sphere(root, 0.365, hair, Vector3(0.0, 2.075, -0.025), Vector3(1.08, 0.68, 1.0))
	if is_girl:
		_add_sphere(root, 0.17, hair, Vector3(-0.31, 1.80, -0.015), Vector3(0.78, 1.42, 0.88))
		_add_sphere(root, 0.17, hair, Vector3(0.31, 1.80, -0.015), Vector3(0.78, 1.42, 0.88))
		_add_sphere(root, 0.12, hair, Vector3(0.38, 2.18, -0.04), Vector3(1.0, 0.9, 1.0))
	else:
		_add_sphere(root, 0.23, hair, Vector3(-0.13, 2.19, 0.12), Vector3(1.0, 0.45, 0.45))
	if is_father:
		var ink := _material(Color("#30343b"))
		for side in [-1.0, 1.0]:
			for mark in range(3):
				var tattoo := _add_sphere(root, 0.035, ink, Vector3(side * (0.36 + float(mark) * 0.012), 0.91 + float(mark) * 0.10, 0.088), Vector3(1.0, 1.8, 0.35))
				tattoo.rotation.z = side * 0.25
	for side in [-1.0, 1.0]:
		_add_sphere(root, 0.082, _material(Color("#fffaf2")), Vector3(side * 0.135, 1.87, 0.315), Vector3(1.0, 1.12, 0.48))
		_add_sphere(root, 0.052, eye, Vector3(side * 0.135, 1.87, 0.357), Vector3(1.0, 1.12, 0.48))
		_add_sphere(root, 0.018, _material(Color("#ffffff")), Vector3(side * 0.145 - 0.012, 1.895, 0.378))
	_add_sphere(root, 0.07, _material(Color("#e9958d")), Vector3(-0.235, 1.73, 0.285), Vector3(1.0, 0.55, 0.25))
	_add_sphere(root, 0.07, _material(Color("#e9958d")), Vector3(0.235, 1.73, 0.285), Vector3(1.0, 0.55, 0.25))
	_add_sphere(root, 0.045, skin, Vector3(0.0, 1.77, 0.34))
	var mouth := _add_mesh(root, _box_mesh(Vector3(0.17, 0.045, 0.025)), mouth_mat, Vector3(0.0, 1.655, 0.325))
	mouth_nodes.append(mouth)
	var name_tag := Label3D.new()
	name_tag.text = label
	name_tag.position = Vector3(0.0, 2.48, 0.0)
	name_tag.font_size = 38
	name_tag.outline_size = 7
	name_tag.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	name_tag.modulate = Color("#26384b")
	root.add_child(name_tag)

func _character_context(label: String, story: String) -> String:
	var context := ""
	for sentence in story.replace("\r", "").replace("!", ".").replace("?", ".").split("."):
		if sentence.to_lower().contains(label.to_lower()):
			context += " " + sentence
	return context if not context.is_empty() else story

func _profile_is_girl(text: String) -> bool:
	for word in ["perempuan", "anak perempuan", "gadis", "siswi", "putri", "cewek"]:
		if text.contains(word): return true
	return text.contains("lintang")

func _profile_is_boy(text: String) -> bool:
	for word in ["laki-laki", "anak laki", "putra", "siswa", "cowok"]:
		if text.contains(word): return true
	return text.contains("zhafran")

func _profile_skin(text: String) -> Color:
	if text.contains("kulit sawo matang") or text.contains("kulit cokelat"): return Color("#b97850")
	if text.contains("kulit gelap"): return Color("#81533f")
	if text.contains("kulit cerah"): return Color("#f3c5a5")
	return Color("#efb58f")

func _profile_hair(text: String) -> Color:
	if text.contains("rambut pirang") or text.contains("rambut kuning"): return Color("#d99a43")
	if text.contains("rambut merah"): return Color("#9a4937")
	if text.contains("rambut cokelat"): return Color("#704638")
	return Color("#29242a")

func _profile_shirt(text: String, fallback: Color) -> Color:
	if text.contains("baju merah") or text.contains("kaus merah"): return Color("#c83d43")
	if text.contains("baju biru") or text.contains("kaus biru"): return Color("#438eb9")
	if text.contains("baju hijau") or text.contains("kaus hijau"): return Color("#5d9c62")
	if text.contains("baju kuning") or text.contains("kaus kuning"): return Color("#e5b33f")
	if text.contains("baju oranye") or text.contains("kaus oranye"): return Color("#e98728")
	return fallback

func _create_cat(label: String, origin: Vector3, index: int) -> void:
	var root := Node3D.new()
	root.position = origin
	root.set_meta("is_animal", true)
	stage.add_child(root)
	character_roots.append(root)
	mouth_nodes.append(null)
	speaker_indices[label] = index
	var orange := _material(Color("#e98728"))
	var cream := _material(Color("#f6d9ad"))
	var dark := _material(Color("#39251d"))
	_add_sphere(root, 0.48, orange, Vector3(0.0, 0.58, 0.0), Vector3(1.35, 0.85, 0.82))
	_add_sphere(root, 0.34, orange, Vector3(0.42, 0.98, 0.0))
	for side in [-1.0, 1.0]:
		var ear := _add_mesh(root, _box_mesh(Vector3(0.19, 0.30, 0.13)), orange, Vector3(0.42 + side * 0.22, 1.27, 0.0))
		ear.rotation.z = side * -0.22
		_add_sphere(root, 0.055, dark, Vector3(0.42 + side * 0.13, 1.02, 0.29))
		var leg := _add_capsule(root, 0.085, 0.42, orange, Vector3(side * 0.30, 0.22, 0.0))
		var leg_list: Array = gesture_nodes[index]["legs"] if index < gesture_nodes.size() else []
		leg_list.append(leg)
		if index < gesture_nodes.size(): gesture_nodes[index]["legs"] = leg_list
		else: gesture_nodes.append({"legs": [leg], "tail": null})
	_add_sphere(root, 0.16, cream, Vector3(0.48, 0.88, 0.26), Vector3(1.0, 0.65, 0.35))
	var tail := _add_capsule(root, 0.075, 0.78, orange, Vector3(-0.57, 0.78, -0.02))
	tail.rotation.z = 1.0
	gesture_nodes[index]["tail"] = tail
	var tag := Label3D.new()
	tag.text = label
	tag.position = Vector3(0.0, 1.65, 0.0)
	tag.font_size = 34
	tag.outline_size = 6
	tag.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	root.add_child(tag)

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
