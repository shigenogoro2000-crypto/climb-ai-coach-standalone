# Climb AI Coach v0.5 — automatic standalone observer

## Build using GitHub (no local terminal required)
1. Upload the contents of the project folder to your repository, preserving `.github/workflows/build.yml` at the repository root.
2. Open **Actions** and select **Build Climb AI Coach Automatic Observer APK**.
3. Wait for the workflow run to finish successfully.
4. Download artifact `climb-coach-auto-observer-apk`.
5. Extract and install `app-debug.apk` on your Android phone.

## First use
1. Open Climb AI Coach.
2. Grant **Display over other apps**.
3. Tap **Start observing** and approve Android's screen capture prompt.
4. Start observing before the first draft action (1/20).
5. Open Climb's draft screen and keep it visible.
6. Keep the assistant panel collapsed while the picker is visible so it does not mask hero cards; expand it between actions when you need more detail. The overlay masks its own rectangle in captured frames to avoid OCR reading itself.

## How automatic confirmation works
- OCR reads the current draft counter, phase and actor label.
- When the counter advances from N to N+1, the tracker compares the previous and current visible Icon picker states.
- A candidate Icon must be the only previously visible name to disappear or the only portrait to become strongly dimmed.
- The same candidate must be detected across two consecutive OCR frames.
- Only then does the app record action N and recalculate recommendations.
- If the change is ambiguous, the action is not recorded and the draft counter mismatch pauses recommendations. Use manual correction/undo/reset controls, or retry after returning to a recognizable draft screen.

## Blue/Red side detection
The app locates the OCR label containing `You`, then samples the blue/red accent strip on the left edge of that player's team panel. It accepts a side only when enough colored pixels are found and one color dominates in two consecutive OCR samples. A manual side override remains available in the expanded overlay. This cue is based on the supplied 720x1600 screenshot and requires validation on the physical device.

## Known limitations
- Automatic Icon confirmation is experimental until verified against real post-ban and post-pick screens. It relies on picker-name disappearance or portrait dimming, not a trained image classifier. The final 20/20 pick is watched while the counter remains at 20; it still needs a visible post-selection frame to be recognized.
- Starting after action 1 cannot reconstruct earlier actions automatically.
- Prefer the `All` picker filter and avoid scrolling while a draft action is being confirmed. If the UI scrolls, filters change, multiple cards change, fewer than four Icon labels remain visible, or OCR is uncertain, the system pauses rather than guessing.
- The supplied workbook does not contain hero-vs-hero win rates, player proficiency or full match-by-match drafts.
- Recommendations use deterministic heuristics, not calibrated win probabilities or a generative LLM.
- The app recommends; it does not interact with Climb or submit selections.
- Performance, side detection and card-state thresholds need real-device testing on the itel P70.

## Privacy and networking
Screen capture begins only after explicit Android consent. OCR, side detection, Icon-state comparison and recommendations run locally. The Android app does not need a server URL, API key, Python backend or internet access.
