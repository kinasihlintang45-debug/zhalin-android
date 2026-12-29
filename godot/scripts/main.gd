extends Node3D

# ZHALIN 3D dialogue prototype.
# Procedural placeholder characters only; final rigged GLB assets and voice audio
# remain separate milestones. Dialogue timing drives the active character's mouth.

const DIALOGUE := [
	{"speaker": "Zhafran", "text": "Lintang, ayo balapan sepeda!"},
	{"speaker": "Lintang", "text": "Tunggu aku, Kak Zhafran!"},
	{"speaker": "Ayah", "text": "Anak-anak, waktunya makan siang!"},
	{"speaker": "Zhafran", "text": "Wah, Ayah sudah masak?"},
	{"speaker": "Lintang", "text": "Aku lapar, Ayah!"}
]
const SPEAKER_INDEX := {"Zhafran": 0, "Lintang": 1, "Ayah": 2}

var elapsed := 0.0
var dialogue_elapsed := 0.0
var dialogue_index := 0
var character_roots: Array[Node3D] = []
var mouth_nodes: Array[MeshInstance3D] = []
var subtitle_label: Label
var speaker_label: Label

func _ready() -> void:
	_create_world()
	_create_ground()
	_create_camera()
	_create_character("Zhafran", Vector3(-2.35, 0.0, 0.0), Color("#3d83c6"), Color("#263b59"), false)
	_create_character("Lintang", Vector3(0.0, 0.0, 0.0), Color("#e58aa9"), Color("#624b85"), true)
	_create_character("Ayah", Vector3(2.35, 0.0, 0.0), Color("#527b70"), Color("#353b45"), false)
	_create_bicycle(Vector3(-2.55, 0.0, -0.85), Color("#e6a83d"))
	_create_bicycle(Vector3(-0.85, 0.0, -0.95), Color("#5b9bd5"))
	_create_vespa(Vector3(2.75, 0.0, -0.9))
	_create_dialogue_ui()
	_show_dialogue()

func _process(delta: float) -> void:
	elapsed += delta
	dialogue_elapsed += delta
	if dialogue_elapsed >= 3.0:
		dialogue_elapsed = 0.0
		dialogue_index = (dialogue_index + 1) % DIALOGUE.size()
		_show_dialogue()

	var active_speaker := int(SPEAKER_INDEX[DIALOGUE[dialogue_index]["speaker"]])
	for i in range(character_roots.size()):
		var root := character_roots[i]
		root.position.y = sin(elapsed * 2.0 + float(i)) * 0.025
		root.rotation.y = sin(elapsed * 0.7 + float(i)) * 0.035
		var speaking := i == active_speaker
		mouth_nodes[i].scale.y = 2.8 if speaking and int(elapsed * 7.0) % 2 == 0 else 0.65
		root.scale = Vector3.ONE * (1.035 if speaking else 1.0)

func _show_dialogue() -> void:
	var line: Dictionary = DIALOGUE[dialogue_index]
	speaker_label.text = str(line["speaker"])
	subtitle_label.text = str(line["text"])

func _create_dialogue_ui() -> void:
	var layer := CanvasLayer.new()
	add_child(layer)
	var panel := PanelContainer.new()
	panel.anchor_left = 0.08
	panel.anchor_right = 0.92
	panel.anchor_top = 0.78
	panel.anchor_bottom = 0.96
	layer.add_child(panel)
	var column := VBoxContainer.new()
	panel.add_child(column)
	speaker_label = Label.new()
	speaker_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	speaker_label.add_theme_font_size_override("font_size", 22)
	speaker_label.add_theme_color_override("font_color", Color("#245c91"))
	column.add_child(speaker_label)
	subtitle_label = Label.new()
	subtitle_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	subtitle_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	subtitle_label.add_theme_font_size_override("font_size", 20)
	subtitle_label.add_theme_color_override("font_color", Color("#172536"))
	column.add_child(subtitle_label)

func _create_world() -> void:
	var world := WorldEnvironment.new()
	var environment := Environment.new()
	environment.background_mode = Environment.BG_COLOR
	environment.background_color = Color("#a9d5ed")
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color("#fff0d9")
	environment.ambient_light_energy = 0.7
	world.environment = environment
	add_child(world)

	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48.0, -28.0, 0.0)
	sun.light_energy = 1.25
	sun.shadow_enabled = true
	add_child(sun)

func _create_ground() -> void:
	var ground := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(12.0, 7.0)
	ground.mesh = plane
	ground.position.y = -0.06
	var mat := _material(Color("#8fbd82"))
	mat.roughness = 1.0
	ground.material_override = mat
	add_child(ground)

func _create_camera() -> void:
	var camera := Camera3D.new()
	camera.position = Vector3(0.0, 2.7, 8.6)
	camera.look_at(Vector3(0.0, 1.25, 0.0), Vector3.UP)
	camera.current = true
	camera.fov = 42.0
	add_child(camera)


func _create_bicycle(origin: Vector3, frame_color: Color) -> void:
	var bike := Node3D.new()
	bike.position = origin
	add_child(bike)
	var rubber := _material(Color("#252a30"))
	var metal := _material(frame_color)
	for x in [-0.48, 0.48]:
		var wheel := TorusMesh.new()
		wheel.inner_radius = 0.19
		wheel.outer_radius = 0.235
		_add_mesh(bike, wheel, rubber, Vector3(x, 0.29, 0.0))
		_add_sphere(bike, 0.055, _material(Color("#b9c4cc")), Vector3(x, 0.29, 0.0))
	# Simple low-poly frame, seat, handlebar and pedals.
	_add_mesh(bike, _box_mesh(Vector3(0.62, 0.045, 0.055)), metal, Vector3(0.0, 0.48, 0.0))
	_add_mesh(bike, _box_mesh(Vector3(0.36, 0.04, 0.05)), metal, Vector3(-0.17, 0.64, 0.0), Vector3(1.0, 1.0, 1.0))
	_add_mesh(bike, _box_mesh(Vector3(0.25, 0.055, 0.12)), _material(Color("#30343b")), Vector3(-0.12, 0.77, 0.0))
	_add_mesh(bike, _box_mesh(Vector3(0.28, 0.045, 0.06)), metal, Vector3(0.49, 0.78, 0.0))

func _create_vespa(origin: Vector3) -> void:
	var scooter := Node3D.new()
	scooter.position = origin
	add_child(scooter)
	var brown := _material(Color("#80513a"))
	var dark := _material(Color("#25282d"))
	var chrome := _material(Color("#b9c4c9"))
	for x in [-0.58, 0.58]:
		var wheel := TorusMesh.new()
		wheel.inner_radius = 0.19
		wheel.outer_radius = 0.245
		_add_mesh(scooter, wheel, dark, Vector3(x, 0.27, 0.0))
		_add_sphere(scooter, 0.07, chrome, Vector3(x, 0.27, 0.0))
	_add_sphere(scooter, 0.43, brown, Vector3(0.0, 0.62, 0.0), Vector3(1.65, 0.82, 0.72))
	_add_sphere(scooter, 0.31, brown, Vector3(0.48, 0.86, 0.0), Vector3(0.65, 1.55, 0.85))
	_add_sphere(scooter, 0.18, chrome, Vector3(0.49, 1.23, 0.0), Vector3(1.0, 0.45, 0.35))
	_add_mesh(scooter, _box_mesh(Vector3(0.62, 0.07, 0.48)), dark, Vector3(-0.12, 1.0, 0.0))
	_add_sphere(scooter, 0.13, _material(Color("#f2df9b")), Vector3(0.58, 1.28, 0.0))

func _box_mesh(size: Vector3) -> BoxMesh:
	var mesh := BoxMesh.new()
	mesh.size = size
	return mesh

func _create_character(label: String, origin: Vector3, shirt_color: Color, pants_color: Color, is_girl: bool) -> void:
	var root := Node3D.new()
	root.position = origin
	add_child(root)
	character_roots.append(root)

	var skin := _material(Color("#f0bd91"))
	var shirt := _material(shirt_color)
	var pants := _material(pants_color)
	var hair := _material(Color("#242329"))
	var eye := _material(Color("#242329"))
	var mouth_mat := _material(Color("#713d3a"))

	_add_capsule(root, 0.28, 0.88, shirt, Vector3(0.0, 1.02, 0.0))
	if is_girl:
		var skirt := CylinderMesh.new()
		skirt.top_radius = 0.25
		skirt.bottom_radius = 0.38
		skirt.height = 0.42
		_add_mesh(root, skirt, pants, Vector3(0.0, 0.61, 0.0))
	else:
		_add_capsule(root, 0.13, 0.52, pants, Vector3(0.0, 0.55, 0.0))

	for side in [-1.0, 1.0]:
		var arm := _capsule_mesh(0.095, 0.66)
		var arm_node := _add_mesh(root, arm, skin, Vector3(side * 0.36, 1.05, 0.0))
		arm_node.rotation.z = side * -0.18
		_add_sphere(root, 0.115, skin, Vector3(side * 0.39, 0.69, 0.0))
		var leg := _capsule_mesh(0.125, 0.68)
		var leg_node := _add_mesh(root, leg, pants, Vector3(side * 0.16, 0.22, 0.0))
		leg_node.rotation.z = side * 0.035

	_add_sphere(root, 0.34, skin, Vector3(0.0, 1.82, 0.0))
	_add_sphere(root, 0.355, hair, Vector3(0.0, 2.035, -0.015), Vector3(1.0, 0.62, 1.0))
	for side in [-1.0, 1.0]:
		_add_sphere(root, 0.047, eye, Vector3(side * 0.125, 1.86, 0.296), Vector3(1.0, 1.15, 0.45))
	_add_sphere(root, 0.045, skin, Vector3(0.0, 1.75, 0.32), Vector3(0.8, 0.8, 0.8))
	var mouth_mesh := BoxMesh.new()
	mouth_mesh.size = Vector3(0.15, 0.035, 0.025)
	var mouth := _add_mesh(root, mouth_mesh, mouth_mat, Vector3(0.0, 1.655, 0.315))
	mouth_nodes.append(mouth)

	var name_tag := Label3D.new()
	name_tag.text = label
	name_tag.position = Vector3(0.0, 2.48, 0.0)
	name_tag.font_size = 42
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
