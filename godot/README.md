# ZHALIN AI 3D prototype

This is the first lightweight 3D preview scaffold, separate from the working Android 2D renderer.

- Engine target: Godot 4.8 stable.
- Rendering target: Compatibility renderer to prioritize broad mobile compatibility.
- Current characters are procedural primitive placeholders, not final character models.
- Mouth movement is a timing placeholder, not yet synchronized to recorded speech.
- The next asset milestone is original, rigged GLB characters for Zhafran, Lintang, and Ayah.
- This folder is not yet embedded in the Android APK. The Android integration must be tested as a separate step.

Open this folder as a Godot project and run the main scene to preview the placeholder characters.

Engine pin: Godot 4.8 stable (official stable release, 10 December 2026). CI smoke test is configured in `.github/workflows/godot-check.yml` and must pass before this prototype is considered validated.
