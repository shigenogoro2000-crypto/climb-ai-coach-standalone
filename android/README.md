# Android app — Climb AI Coach v0.5.0

## On-device capabilities
- Screen capture through user-approved Android MediaProjection.
- OCR through the bundled ML Kit Latin model.
- Climb-specific screen parsing for the 1–20 draft counter, actor labels, available Icons and team panel.
- Automatic pick/ban confirmation from one uniquely disappeared or visibly dimmed Icon after the action counter changes; the same candidate must remain stable across two OCR samples.
- Blue/Red inference from the color accent beside the OCR-detected `You` panel, requiring two consistent high-confidence samples.
- Automatic local recommendation refresh after each confirmed action.
- Manual side override and draft correction tools for ambiguous screens.
- Bundled `heroes_patch_5_1.json` with all 40 Icons and Kotlin draft/strategy heuristics.
- No backend URL/API key fields and no network dependency in the Android app.

## Build and use
1. Open this `android/` folder in Android Studio, or run the repository GitHub Actions workflow.
2. Install the debug APK.
3. Grant **Display over other apps** and screen-capture permission.
4. Start observing before draft action 1/20.
5. Keep the draft screen visible after each selection and inspect the overlay's recognition status.

## Important limitations
Automatic Icon-state detection is experimental until checked against actual post-ban and post-pick screens on the itel P70. If the UI scrolls, filters change, more than one card changes, OCR misses the action label, or the selected card is neither removed nor dimmed, the tracker pauses rather than guessing. Starting mid-draft cannot recover previous actions. Candidate rankings are deterministic workbook heuristics, not calibrated win probabilities or learned opponent predictions. The app recommends only; it never controls Climb.
