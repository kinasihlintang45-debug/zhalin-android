# ZHALIN AI 3D Story Studio prototype

This is the standalone Godot 4.8 3D story-preview project. It is separate from the Android 2D renderer.

## Current capability
- Compatibility renderer targets broad mobile-device support.
- Users can enter a story title, define up to six arbitrary character names, and enter dialogue in the form `Character: spoken line`.
- The scene builds simple procedural 3D placeholder characters for the current cast. It is no longer hard-coded to Zhafran, Lintang, and Ayah.
- Dialogue subtitles cycle between speakers; the current speaker gets simple mouth movement and a subtle scale cue.
- A basic lit 3D stage and camera are created at runtime.

## Important limitations
- This is a real-time 3D preview prototype, not yet an MP4/video exporter.
- Character models are primitive placeholders, not rigged GLB characters with detailed faces, clothing, gestures, or facial expressions.
- Mouth movement is timed, not synchronized to actual speech audio.
- No distinct voice audio is connected to this 3D prototype yet.
- The Godot project is not yet embedded in the Android APK. The Android application currently continues to use its existing 2D local renderer.

## Next milestones
1. Export and validate a standalone Android 3D preview APK.
2. Integrate the Godot runtime into the main Android app without breaking the 2D path.
3. Add scene/camera animation and a reliable MP4 rendering/export pipeline.
4. Add rigged original characters, per-character voice playback, and audio-driven lip sync.
5. Add project save/load and asset-reference handoff between the Android editor and 3D scene.

No paid cloud rendering, billing account, or API secret is required for this prototype.

Engine pin: Godot 4.8 stable. CI smoke test is configured in `.github/workflows/godot-check.yml`.
