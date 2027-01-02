# ZHALIN AI — 3D MP4 integration status

Last updated: 2027-01-02

## Verified current state

- The Android app's existing MP4 path is `LocalVideoRenderer.java`, which draws frames with Android `Canvas` and is 2D.
- The Godot 4.8 project under `godot/` creates a real-time 3D scene with procedural placeholder characters, a camera, lighting, stage, dialogue subtitles, and basic speaking gestures.
- Godot 4.8 is embedded in the Android app through `GodotFragment` / `GodotHost`; the Android APK CI build completed successfully on 2027-01-01.
- `MainActivity` includes a PixelCopy → MediaCodec H.264 → MediaMuxer MP4 path. This code has compiled in CI, but has not yet been verified on a physical Android device.
- On 2027-01-02, the preview refresh path was corrected so building a plan while the Godot preview is open recreates the fragment and passes the latest title, story, cast, and dialogue launch arguments.

## Work added in this integration branch

- `godot/export_presets.cfg` now defines an Android AAR export using Godot 4.8 Gradle export, arm64-v8a, Android API 23 minimum, and the Godot app-library entry point.
- `.github/workflows/godot-android-aar.yml` attempts to import/test the Godot project, export the AAR, and upload the AAR plus plugin dependencies as a CI artifact.
- This is an integration build step only. It does not prove that the AAR builds, that the app hosts Godot, or that Android can export MP4.

## Required next implementation

1. Install the current APK on a physical Android device and verify that the embedded Godot scene opens and receives the latest story, cast, and dialogue.
2. Exercise PixelCopy on the actual Godot SurfaceView; confirm it returns non-empty frames on supported Android GPUs.
3. Exercise MediaCodec H.264 encoding and MediaMuxer finalization on-device; verify the MP4 with `ffprobe` and decode sample frames.
4. Inspect decoded frames for actual 3D geometry, perspective, depth, and lighting, and test audio/video synchronization.
5. Add/mux generated or recorded character audio and subtitles into the MP4 pipeline, then repeat on-device tests across encoder implementations.

## Release gate

Do not enable or advertise Android MP4 export as 3D until the MP4 created by the Android app itself passes the checks above. A successful Gradle build, AAR export, Godot editor preview, or desktop CI MP4 is not sufficient evidence.

## Official integration reference

Follow Godot 4.8's Android embedding guide:
https://docs.godotengine.org/en/4.8/tutorials/platform/android/embedding_in_android_projects.html
