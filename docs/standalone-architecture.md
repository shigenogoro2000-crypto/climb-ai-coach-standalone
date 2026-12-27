# Standalone Android architecture — v0.4

## Runtime data flow

1. Android MediaProjection captures the screen only after the user approves the system prompt.
2. Google ML Kit bundled text recognition reads the captured frame on the phone.
3. `ClimbScreenParser` detects the draft/tactics screen labels and 20-action counter.
4. The user manually confirms each pick or ban in the overlay. OCR-visible hero names are not yet treated as proof of a confirmed selection.
5. `LocalClimbEngine` loads `heroes_patch_5_1.json` from the APK assets and calculates pick/ban candidate rankings or a provisional doctrine recommendation locally.
6. The overlay displays the analysis. No network request is made.

## What is bundled

- `assets/heroes_patch_5_1.json`: 40 Icons and all workbook fields.
- `LocalClimbEngine.kt`: Kotlin port of the provisional Python scoring logic.
- ML Kit text-recognition model dependency.

## What is intentionally not included at runtime

- Python, FastAPI, Uvicorn, or a local web server.
- OpenAI API calls or a generative language model.
- Internet permission in the Android manifest.

The Python backend remains in the repository so the scoring behavior can be tested and extended by developers; it is not packaged into or called by the Android app.

## Recommendation semantics

The displayed scores are heuristic rankings built from the Patch 5.1 workbook's win-rate samples, tier, draft priority, roles, and composition attributes. They are not win probabilities. The workbook has no direct matchup matrix and no historical draft-by-draft opponent records, so the enemy candidate list is not a calibrated next-pick prediction.

## Next engineering milestones

1. Capture real post-selection screenshots and build visual confirmation for picked/banned states.
2. Automatically synchronize confirmed OCR events with the draft state, with a manual correction mechanism.
3. Collect complete draft histories (side, action order, picks, bans, opponent, result) rather than only match results.
4. Calibrate opponent candidate probabilities only after adequate draft-level data is available.
5. Add player-specific attributes/proficiencies and tactical control optimization when those data are supplied.
6. Profile CPU, memory, battery and game frame-rate impact on the actual itel P70.
