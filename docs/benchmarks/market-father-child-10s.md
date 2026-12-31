# ZHALIN 3D Story Fidelity Benchmark

This benchmark is a repeatable acceptance fixture for comparing ZHALIN output with the independently created 10-second father-and-child market animation.

## Reference story

A father takes his young child to a traditional market to buy vegetables. They arrive together, inspect fresh produce, choose vegetables with the seller, pay, pack the shopping basket, and leave together.

## Required storyboard

| Time | Location | Required visible action | Required continuity |
|---|---|---|---|
| 0–2 s | Market entrance | Father and child walk into the market carrying an empty basket | Same father, child, clothes and basket throughout |
| 2–4 s | Vegetable stall | They stop and look over tomatoes, leafy greens and carrots | Produce is visibly 3D and belongs to the stall |
| 4–6 s | Vegetable stall | Child selects produce; seller hands over vegetables | Hands and produce visibly interact |
| 6–8 s | Stall counter | Father pays; child puts vegetables in the basket | Basket contents change and remain present |
| 8–10 s | Market aisle | Father and child walk away with the filled basket | Same characters and purchased vegetables |

## Required scene data contract

Every generated scene must carry:
- start_seconds, duration_seconds
- location, time_of_day, environment
- characters with stable IDs and appearance references
- actions with actor, verb, target and optional prop
- dialogue with speaker and exact text
- camera with shot type, target and movement
- props with stable IDs and state changes

## Acceptance checks

1. Rendered duration is 10 seconds (tolerance ±0.25 s).
2. Output is an actual 3D render, not a 2D composition or a static image sequence presented as 3D.
3. All five beats occur in order and are visually distinguishable.
4. Father, child, seller and basket retain identity across cuts.
5. The selected vegetables appear in the basket after the purchase and remain there in the exit shot.
6. A second, unrelated script produces different locations, props and actions; it must not reuse this market sequence.
7. The Android app itself exports and saves the MP4. A desktop/CI render is not an Android end-to-end pass.

## Current known limitation

The current Android main MP4 button still uses the legacy 2D LocalVideoRenderer. The Godot integration is a separate 3D preview path. This benchmark is therefore NOT passed until the Android export path is replaced and verified on-device.