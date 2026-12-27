# Climb AI Coach v0.4 — Standalone Android build

## What standalone means in this version
- The 40-Icon Patch 5.1 database is bundled in the APK.
- OCR uses the bundled on-device ML Kit Latin text-recognition model.
- Draft rankings, enemy candidate rankings and the provisional doctrine suggestion run in Kotlin on the phone.
- No server URL, API key, Python runtime, cloud service, or internet connection is required for these features.
- The Python backend remains in this repository as a reference/test implementation only; the Android app does not call it.

## Build the APK with GitHub (no local terminal required)
1. Upload the contents of this project folder to your GitHub repository, preserving hidden `.github/workflows/build.yml`.
2. Open the repository's **Actions** tab.
3. Open **Build Climb AI Coach APK**. The workflow runs on each push to `main`; use **Run workflow** for a manual build.
4. Download the `climb-coach-standalone-apk` artifact.
5. Extract the artifact ZIP and install `app-debug.apk` on your Android phone.

## Build with Android Studio
1. Open the `android/` folder in Android Studio.
2. Allow Gradle sync.
3. Select the `app` run configuration and build a debug APK.

## First use on the phone
1. Open Climb AI Coach.
2. Grant **Display over other apps** when asked.
3. Tap **Start observing** and approve Android's screen-capture prompt.
4. Switch to Climb and expand the floating panel.
5. Choose whether you are Blue or Red side.
6. Confirm each ban/pick manually in the panel. The local engine recalculates advice after each confirmed entry.

## Current limitations
- Draft screen OCR detects phase/action labels, the 1–20 counter, timer and visible Icon names. It does not yet automatically confirm a picked or banned Icon. Confirm each action manually in the overlay.
- Blue/Red side must be selected manually.
- Recommendations are deterministic heuristics using the supplied Patch 5.1 dataset, not a generative LLM and not calibrated win probabilities.
- There is no direct hero-vs-hero matchup table in the supplied workbook.
- Opponent next-pick candidates are rankings from available hero/role data, not learned predictions. Match-result-only history is insufficient to learn precise drafting patterns.
- The doctrine suggestion is provisional; the app does not automatically set the eleven in-game tactics controls.
- Device performance, overlay behavior and screen capture still need testing on the exact itel P70 unit.

## Offline behavior
After installation, the app's OCR and recommendation engine can operate without internet. Android's first-time APK installation is still required, and GitHub Actions needs internet to build the APK.
