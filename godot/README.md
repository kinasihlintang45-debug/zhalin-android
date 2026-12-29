# ZHALIN AI 3D prototype

This is the first lightweight 3D dialogue preview scaffold, separate from the working Android 2D renderer.

- Engine target: Godot 4.8 stable.
- Rendering target: Compatibility renderer to prioritize broad mobile compatibility.
- Current characters are procedural primitive placeholders, not final character models.
- A timed five-line dialogue sequence changes the active speaker, displays subtitles, and animates only that speaker's mouth.
- The yard scene now includes two low-poly bicycles and a stylized vintage brown Vespa as procedural placeholder props.
- Mouth movement is a visual timing placeholder; it is not synchronized to recorded or synthesized speech.
- No distinct character voice audio is connected to this 3D prototype yet.
- The next asset milestone is original, rigged GLB characters for Zhafran, Lintang, and Ayah, followed by per-character voice playback and audio-driven lip sync.
- This folder is not yet embedded in the Android APK. Android integration must be tested separately.

Open this folder as a Godot project and run the main scene to preview the placeholder characters and timed dialogue.

Engine pin: Godot 4.8 stable. CI smoke test is configured in `.github/workflows/godot-check.yml`; the latest run must pass before this prototype is considered validated.
