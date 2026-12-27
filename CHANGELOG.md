# Changelog

## v0.5.0 — automatic draft observer (experimental)
- Added a visual-state tracker that watches action counter transitions.
- Added conservative automatic pick/ban confirmation from a unique disappeared or dimmed picker Icon, stabilized across two OCR frames.
- Added automatic Blue/Red side detection from the user team's colored panel accent, stabilized across two high-confidence OCR frames.
- Added automatic local recommendation refresh after confirmed actions.
- Added mismatch/ambiguity pause behavior and retained manual override/correction controls.
- Updated app version to 0.5.0 and GitHub artifact name to `climb-coach-auto-observer-apk`.

## v0.4.0 — standalone Android prototype
- Removed server URL/API key runtime dependency.
- Bundled the 40-Icon Patch 5.1 dataset and Kotlin recommendation engine.
- Added on-device ML Kit OCR and MediaProjection capture foundation.
