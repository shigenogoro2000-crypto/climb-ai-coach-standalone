# Climb AI Coach v0.4 — Standalone Android prototype

This version removes the runtime dependency on the Python server. The Android app bundles the Patch 5.1 hero data and runs the lightweight recommendation logic locally in Kotlin.

## Android app
- On-device screen capture and OCR.
- 40-Icon Patch 5.1 database bundled in app assets.
- Local draft pick/ban candidate rankings.
- Local enemy composition hypothesis.
- Local provisional doctrine recommendation after your five picks are recorded.
- No server URL, API key, Python installation, or internet connection required at runtime.

## Build APK without PowerShell
Upload the contents of this repository to GitHub, including `.github/workflows/build.yml`. Open **Actions**, run **Build Climb AI Coach APK**, then download artifact `climb-coach-standalone-apk`.

## Android limitations at v0.4
- OCR recognizes visible draft state but does not automatically certify picked/banned Icon states; confirm picks/bans in the overlay.
- Blue/Red side is manually selected.
- Recommendations are explainable heuristics, not win probabilities.
- No direct counter matrix or historical opponent draft model is available yet.
- Device testing on the exact itel P70 is still required.

The `backend/` folder is retained as an offline-development reference and test implementation. The Android app does not call it. See `RUN.md` for setup instructions.
