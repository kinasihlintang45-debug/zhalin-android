# ZHALIN AI — 3D MP4 integration status

Last updated: 2026-12-30

## Truthful current state

- The Android app's current MP4 path is `LocalVideoRenderer.java`, which draws frames with Android `Canvas` and is 2D.
- The Godot project under `godot/` builds a real-time 3D scene.
- The existing `.github/workflows/render-3d.yml` renders a separate CI sample. That does not mean the Android app's MP4 button uses Godot.
- The Android UI now explicitly labels the existing renderer as 2D and disables the MP4 render button. This is a deliberate safety gate; it prevents another misleading 2D export.

## Required implementation before enabling MP4 export

1. Export the Godot project as an Android AAR using a Godot 4.8 Android export preset and matching export templates.
2. Embed the AAR into the existing Android application and host the Godot engine using the supported Godot Android APIs.
3. Add a host-to-Godot interface for the story title, cast, dialogue, and duration.
4. Implement a frame-capture pipeline from the Godot 3D viewport to Android MediaCodec (H.264), then mux narration/audio and subtitles.
5. Verify an actual MP4 produced on Android: inspect video stream metadata and inspect decoded frames to confirm perspective, depth, lighting, and 3D character geometry.
6. Only after all checks pass, re-enable the MP4 button and create a release candidate APK.

## Current acceptance gate

Do not label any APK or MP4 as a completed 3D-video release until the Android-generated MP4 itself has passed the checks above. A successful Gradle build, Godot preview, or desktop CI sample alone is insufficient.

## Official integration approach

Follow the Godot 4.8 documentation for embedding Godot in Android projects:
https://docs.godotengine.org/en/4.8/tutorials/platform/android/embedding_in_android_projects.html

Godot documents exporting the project as an AAR, adding its AAR/JAR dependencies to the Android app, and hosting the engine with GodotActivity/GodotFragment. The current Java app still needs the separate frame-capture and MediaCodec pipeline described above.
