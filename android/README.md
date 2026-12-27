# Android app — standalone observer and draft coach v0.4

## On-device capabilities
- Screen capture through user-approved Android MediaProjection.
- OCR through the bundled ML Kit Latin model.
- Climb-specific screen parsing.
- Bundled `heroes_patch_5_1.json` with all 40 Icons.
- Kotlin implementation of the existing lightweight draft/strategy heuristics.
- No backend URL/API key fields and no network dependency in the Android app.

## Build and use
1. Open this `android/` folder in Android Studio, or use the repository GitHub Actions workflow.
2. Install the debug APK.
3. Grant **Display over other apps** and screen-capture permission.
4. Select your side and manually confirm each draft action using the overlay.

## Important limitations
OCR does not yet turn visual states into confirmed pick/ban events. The user must confirm each action in the dashboard. The scoring engine is heuristic, not a trained ML model or calibrated win-probability model.
