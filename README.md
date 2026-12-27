# Climb AI Coach v0.5 — Automatic standalone observer

This Android revision adds experimental automatic draft-state synchronization to the offline app.

## What v0.5 adds
- Automatic Blue/Red side inference from the colored side accent adjacent to the OCR line containing `You`; two consecutive high-confidence reads are required before the side is accepted.
- Action transition tracking using the live `x/20` counter and the previous action label (`Your ban`, `Enemy ban`, `Your pick`, `Enemy pick`).
- Automatic pick/ban confirmation when exactly one Icon disappears from the visible picker set or its portrait is strongly dimmed after the action counter advances.
- Two consecutive OCR samples are required for the same candidate before the action is committed.
- Continuous local recommendation refresh after each confirmed action.
- Fail-closed behavior: ambiguous or low-confidence changes pause auto-tracking rather than inventing a selection. Keep the overlay collapsed and avoid scrolling/changing role filters during action confirmation.
- Manual Blue/Red override and manual correction controls remain available.

## Important calibration note
The supplied screenshots show the user team panel with a blue accent and the opposing panel with a red accent. The side detector uses that visible cue. The supplied draft screenshot is from the pre-selection state; no post-selection screenshot was supplied. Therefore the selected-Icon detector uses conservative disappearance/dimming heuristics and still needs calibration against a real post-ban and post-pick screen on the itel P70. It must not be treated as fully validated until those tests pass.

## Android app
- On-device MediaProjection capture with explicit Android consent.
- Bundled ML Kit Latin text recognition.
- Local 40-Icon Patch 5.1 workbook dataset.
- Kotlin draft and strategy heuristics.
- No server URL, API key, Python runtime, or internet connection required at runtime.
- The app never taps, bans, picks, or controls Climb.

## Build APK with GitHub
1. Upload the contents of this repository to GitHub, preserving `.github/workflows/build.yml` at the repository root.
2. Open **Actions** and select **Build Climb AI Coach Automatic Observer APK**.
3. Download artifact `climb-coach-auto-observer-apk` after a successful run.
4. Extract `app-debug.apk` and install it on Android.

## Start-of-draft requirement
For automatic synchronization, start observing before action 1 of the draft. If the observer starts after the draft has begun, the local action log cannot reconstruct earlier picks/bans from the current evidence; recommendations pause on a counter mismatch.

## Recommendation semantics
Displayed candidate scores are relative heuristics based on the supplied Patch 5.1 workbook. They are not win probabilities, direct hero-vs-hero counter rates, or learned opponent predictions. Match results alone do not provide draft histories needed to learn enemy pick sequences.

The `backend/` folder remains for developer-side reference/tests only. The Android app does not call it.

## Verification status
- 14 Kotlin unit tests cover the local draft tracker and side detector.
- 7 Python reference-engine tests pass.
- The parser source compiles in a local Kotlin check.
- A full Android APK build and physical itel P70 test still need to run through GitHub Actions and on-device installation.
- See [`docs/auto-observer-validation.md`](docs/auto-observer-validation.md) for implemented behavior and calibration limits.
