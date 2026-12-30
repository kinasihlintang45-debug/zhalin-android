# ZHALIN AI — 3D MP4 integration status

Last updated: 2026-12-30

## Verified current state

- The Android app's existing MP4 path is `LocalVideoRenderer.java`, which draws frames with Android `Canvas` and is 2D.
- The Godot 4.8 project under `godot/` creates a real-time 3D scene with procedural placeholder characters, a camera, lighting, stage, dialogue subtitles, and basic speaking gestures.
- The Godot project is still a separate prototype; it is not hosted inside the Android app yet.
- The Android UI keeps the old 2D MP4 export disabled on the integration branch. Do not present it as a 3D export.

## Work added in this integration branch

- `godot/export_presets.cfg` now defines an Android AAR export using Godot 4.8 Gradle export, arm64-v8a, Android API 23 minimum, and the Godot app-library entry point.
- `.github/workflows/godot-android-aar.yml` attempts to import/test the Godot project, export the AAR, and upload the AAR plus plugin dependencies as a CI artifact.
- This is an integration build step only. It does not prove that the AAR builds, that the app hosts Godot, or that Android can export MP4.

## Required next implementation

1. Run and fix the Godot Android AAR workflow until the exported AAR and any `aar_deps` are verified.
2. Add the AAR and its dependencies to the Android Gradle build.
3. Add a dedicated Godot host Activity (or supported fragment host) without disrupting the existing Java editor and owner authentication.
4. Add a clear in-app entry point to open the 3D studio and pass story title, cast, and dialogue into Godot.
5. Add a real Android 3D frame-capture pipeline to MediaCodec (H.264), then mux recorded character voices and subtitles.
6. Build and install the APK on a physical Android device; confirm the embedded 3D studio opens and renders.
7. Generate an MP4 from the Android app itself, inspect stream metadata and decoded frames for real 3D geometry, perspective, depth, and lighting, and test audio/video synchronization.

## Release gate

Do not enable or advertise Android MP4 export as 3D until the MP4 created by the Android app itself passes the checks above. A successful Gradle build, AAR export, Godot editor preview, or desktop CI MP4 is not sufficient evidence.

## Official integration reference

Follow Godot 4.8's Android embedding guide:
https://docs.godotengine.org/en/4.8/tutorials/platform/android/embedding_in_android_projects.html
