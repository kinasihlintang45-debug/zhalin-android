extends SceneTree

func _initialize() -> void:
	var planner := StoryPlanner.new()
	var forest := StoryPlanner.build_plan("Anak tersesat di hutan. Ia mencari jalan pulang.", "Bima", "Bima: Aku takut.")
	var beach := StoryPlanner.build_plan("Ayah dan anak bermain di pantai. Ombak datang.", "Ayah\nNia", "Nia: Ayo bermain!")
	assert(forest.source_hash != beach.source_hash)
	assert(forest.scenes[0].location == "forest")
	assert(forest.scenes[1].action == "search")
	assert(beach.scenes[0].location == "beach")
	assert(StoryPlanner.is_current(forest, "Anak tersesat di hutan. Ia mencari jalan pulang.", "Bima", "Bima: Aku takut."))
	assert(not StoryPlanner.is_current(forest, "Anak tersesat di hutan. Ia pulang.", "Bima", "Bima: Aku takut."))
	print("StoryPlanner tests passed")
	quit()
