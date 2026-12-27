# Standalone Android architecture — v0.5

## Runtime flow
1. MediaProjection captures the screen after explicit Android consent.
2. Bundled ML Kit text recognition runs on-device and returns OCR text plus line bounding boxes.
3. `ClimbScreenParser` detects the draft phase, action counter, actor label, visible Icon names, and the user-side accent color.
4. For each OCR line containing a known Icon name in the picker region, the parser samples a portrait patch above the label and records average luminance/saturation.
5. `AutoDraftTracker` detects an action-counter transition. It requires at least five previously visible Icon names and at least four current names as the before/after evidence gate. Keep the `All` picker filter selected where possible. It compares the old and new visible Icon sets and portrait metrics. A unique disappeared/dimmed Icon must persist across two OCR samples before it emits a confirmed action.
6. The overlay records the action only if it matches the expected local action number and phase. It then recalculates recommendations immediately.
7. If the Icon change is ambiguous, the counter jumps, or the local log is out of sync, the tracker reports the reason and pauses recommendations rather than guessing.

## Blue/Red side
`ClimbScreenParser` locates the OCR line containing `You` and samples a narrow inner accent strip on the left edge of that team panel, avoiding the adjacent outer border. The supplied screenshot shows a blue accent for the top user panel and a red accent for the lower opponent panel. The detector requires a minimum number of colored pixels and a dominant-color confidence threshold. `SideDetectionStabilizer` requires two consistent high-confidence OCR samples before accepting or changing the side; a weak sample does not erase the last confirmed side. Manual override is retained if the detector cannot confidently classify the side. During capture, the overlay rectangle is masked so OCR does not read the assistant itself; keep it collapsed while the picker is in view to avoid hiding hero cards.

## What is bundled
- `assets/heroes_patch_5_1.json`: 40 Icons and source workbook fields.
- `ClimbScreenParser.kt`: Climb-specific text, geometry and pixel-color parsing.
- `AutoDraftTracker.kt`: conservative action transition and candidate confirmation state machine.
- `SideDetectionStabilizer.kt`: two-frame Blue/Red confidence confirmation.
- `DraftState.kt`: validates expected action number, ban/pick phase, duplicate Icons and per-side action limits.
- `LocalClimbEngine.kt`: offline pick/ban rankings and provisional doctrine analysis.
- ML Kit Latin text-recognition model dependency.

## Limits and calibration
The user's supplied screenshot shows the live initial ban screen but not a post-ban/post-pick result. Therefore the current automatic Icon-state detector is a prototype heuristic based on disappearance or strong portrait dimming. It is not a trained visual classifier and is not yet validated against Climb's selected-state appearance. It must be tested against actual post-ban and post-pick screenshots before being considered reliable. Ambiguous frames do not create draft actions.

The app should start observing before action 1. It cannot infer earlier actions if it joins mid-draft based on the currently available screenshots. Recommendations are relative workbook-based heuristics, not probability estimates. The app does not click or control the game.
