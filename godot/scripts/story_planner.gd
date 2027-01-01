class_name StoryPlanner
extends RefCounted

# Deterministic, offline story-to-scene planner. Every plan is tied to the
# exact source text so stale scene plans can be rejected by the caller.
const LOCATION_RULES := {
	"forest": ["hutan", "rimba", "forest"],
	"garden": ["taman", "kebun", "garden", "park"],
	"beach": ["pantai", "laut", "ombak", "pasir", "beach"],
	"village": ["desa", "kampung", "sawah", "ladang"],
	"city": ["kota", "jalan raya", "gedung", "apartemen"],
	"house": ["rumah", "kamar", "dapur", "ruang tamu"],
	"school": ["sekolah", "kelas", "guru", "murid"]
}
const ACTION_RULES := {
	"walk": ["berjalan", "pergi", "melangkah", "berlari", "mengejar"],
	"talk": ["berkata", "bicara", "bertanya", "menjawab", "berteriak"],
	"help": ["menolong", "membantu", "menyelamatkan", "merangkul"],
	"play": ["bermain", "tertawa", "bercanda", "melompat"],
	"search": ["mencari", "tersesat", "menemukan", "mengamati"],
	"sit": ["duduk", "beristirahat", "menunggu"],
	"cry": ["menangis", "bersedih", "kecewa"],
	"celebrate": ["merayakan", "bersorak", "senang", "gembira"]
}

static func build_plan(story: String, cast_text: String, dialogue_text: String) -> Dictionary:
	var source := story.strip_edges() + "\n--CAST--\n" + cast_text.strip_edges() + "\n--DIALOGUE--\n" + dialogue_text.strip_edges()
	var digest := "%08x" % source.hash()
	var cast: Array[String] = []
	for raw_name in cast_text.split("\n"):
		var name := raw_name.strip_edges()
		if not name.is_empty() and not cast.has(name):
			cast.append(name)
	var blocks: Array[String] = []
	for paragraph in story.replace("\r", "").split("\n"):
		for sentence in paragraph.split("."):
			var clean := sentence.strip_edges()
			if not clean.is_empty():
				blocks.append(clean)
	if blocks.is_empty():
		for line in dialogue_text.split("\n"):
			var clean := line.strip_edges()
			if not clean.is_empty():
				blocks.append(clean)
	var scenes: Array[Dictionary] = []
	for i in range(blocks.size()):
		var lower := blocks[i].to_lower()
		scenes.append({
			"index": i,
			"text": blocks[i],
			"location": _match_rule(lower, LOCATION_RULES, "open"),
			"action": _match_rule(lower, ACTION_RULES, "idle"),
			"mood": _detect_mood(lower),
			"duration_weight": max(1, blocks[i].split(" ").size())
		})
	return {"source_hash": digest, "cast": cast, "scenes": scenes, "scene_count": scenes.size()}

static func is_current(plan: Dictionary, story: String, cast_text: String, dialogue_text: String) -> bool:
	var source := story.strip_edges() + "\n--CAST--\n" + cast_text.strip_edges() + "\n--DIALOGUE--\n" + dialogue_text.strip_edges()
	return str(plan.get("source_hash", "")) == ("%08x" % source.hash())

static func _match_rule(text: String, rules: Dictionary, fallback: String) -> String:
	for key in rules:
		for word in rules[key]:
			if text.contains(word):
				return str(key)
	return fallback

static func _detect_mood(text: String) -> String:
	for word in ["takut", "cemas", "bahaya", "tersesat"]:
		if text.contains(word): return "tense"
	for word in ["sedih", "menangis", "kecewa"]:
		if text.contains(word): return "sad"
	for word in ["senang", "gembira", "tertawa", "bahagia"]:
		if text.contains(word): return "happy"
	return "neutral"
