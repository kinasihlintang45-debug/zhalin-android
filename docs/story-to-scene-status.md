# Story-to-scene implementation status

## Added in this change

- `godot/scripts/story_planner.gd`: offline deterministic planner that splits story text into ordered beats, detects a first-pass location/action/mood tag, records cast, and binds the plan to a source hash.
- `godot/tests/story_planner_test.gd`: headless regression fixture covering different stories, location/action detection, and stale-plan rejection.

## Important limitations

This is a first-pass rule-based planner, not a semantic AI model. It does not yet create production-quality character rigs, understand arbitrary Indonesian prose, generate missing 3D assets, or guarantee story-faithful animation. The current Android activity still uses the 2D `LocalVideoRenderer` path and does not host the Godot AAR. Do not enable 3D MP4 export until the Android embedding and frame-capture pipeline are implemented and device-tested.

## Next integration steps

1. Connect the Android editor's latest story/cast/dialogue snapshot to Godot using a versioned JSON contract.
2. Use `StoryPlanner.build_plan` to create scene beats and reject plans whose source hash no longer matches the current editor content.
3. Replace the prototype's generic stage with per-beat environment props, character targets, action animations, and camera cues.
4. Embed the exported Godot AAR in the Android app and test the Godot host lifecycle.
5. Capture Godot frames into an Android H.264 encoder surface, mux audio, and publish the MP4 via MediaStore.
6. Run the two-story acceptance test on a physical Android device.

## Headless test

Run with Godot 4.8:

```sh
godot --headless --path godot --script res://tests/story_planner_test.gd
```
