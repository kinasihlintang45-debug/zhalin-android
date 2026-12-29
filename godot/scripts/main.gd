extends Node3D

# Lightweight placeholder characters for the first 3D pipeline test.
# Final production characters will be rigged GLB assets with licensed materials.

var elapsed := 0.0
var character_roots: Array[Node3D] = []
var body_nodes: Array[Node3D] = []
var mouth_nodes: Array[MeshInstance3D] = []

func _ready() -> void:
	_create_world()
	_create_ground()
	_create_camera()
	_create_character("Zhafran", Vector3(-2.35, 0.0, 0.0), Color("#3d83c6"), Color("#263b59"), false)
	_create_character("Lintang", Vector3(0.0, 0.0, 0.0), Color("#e58aa9"), Color("#624b85"), true)
	_create_character("Ayah", Vector3(2.35, 0.0, 0.0), Color("#527b70"), Color("#353b45"), false)

func _process(delta: float) -> void:
	elapsed += delta
	var active_speaker := int(floor(elapsed / 3.0)) % mouth_nodes.size()
	for i in range(character_roots.size()):
		character_roots[i].position.y = sin(elapsed * 2.0 + float(i)) * 0.025
		character_roots[i].rotation.y = sin(elapsed * 0.7 + float(i)) * 0.035
		mouth_nodes[i].scale.y = 2.6 if i == active_speaker else 0.75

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
	var mat := StandardMaterial3D.new()
	mat.albedo_color = Color("#8fbd82")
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

	# Torso and lower body.
	_add_capsule(root, 0.28, 0.88, shirt, Vector3(0.0, 1.02, 0.0))
	if is_girl:
		var skirt := CylinderMesh.new()
		skirt.top_radius = 0.25
		skirt.bottom_radius = 0.38
		skirt.height = 0.42
		_add_mesh(root, skirt, pants, Vector3(0.0, 0.61, 0.0))
	else:
		_add_capsule(root, 0.13, 0.52, pants, Vector3(0.0, 0.55, 0.0))

	# Arms, hands, and legs.
	for side in [-1.0, 1.0]:
		var arm := _capsule_mesh(0.095, 0.66)
		var arm_node := _add_mesh(root, arm, skin, Vector3(side * 0.36, 1.05, 0.0))
		arm_node.rotation.z = side * -0.18
		_add_sphere(root, 0.115, skin, Vector3(side * 0.39, 0.69, 0.0))
		var leg := _capsule_mesh(0.125, 0.68)
		var leg_node := _add_mesh(root, leg, pants, Vector3(side * 0.16, 0.22, 0.0))
		leg_node.rotation.z = side * 0.035

	# Head, stylized hair cap, eyes, nose, and mouth.
	_add_sphere(root, 0.34, skin, Vector3(0.0, 1.82, 0.0))
	_add_sphere(root, 0.355, hair, Vector3(0.0, 2.035, -0.015), Vector3(1.0, 0.62, 1.0))
	for side in [-1.0, 1.0]:
		_add_sphere(root, 0.047, eye, Vector3(side * 0.125, 1.86, 0.296), Vector3(1.0, 1.15, 0.45))
	_add_sphere(root, 0.045, skin, Vector3(0.0, 1.75, 0.32), Vector3(0.8, 0.8, 0.8))
	var mouth_mesh := BoxMesh.new()
	mouth_mesh.size = Vector3(0.15, 0.035, 0.025)
	var mouth := _add_mesh(root, mouth_mesh, mouth_mat, Vector3(0.0, 1.655, 0.315))
	mouth_nodes.append(mouth)
	body_nodes.append(root)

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
