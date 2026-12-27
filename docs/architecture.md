# Architecture — Climb AI Coach

## Product behavior

The user manually starts observation. The assistant watches the game, maintains a draft state, and proactively recommends the next action. It never taps the game or submits picks/bans.

## Components

1. **Android client**
   - Native Kotlin application and expandable dashboard/overlay.
   - User-approved MediaProjection capture in a foreground service.
   - Google ML Kit Latin text recognition runs locally on the captured screen.
   - Climb-specific parser detects draft/tactics screens, draft action counter, action label, timer, visible Icon labels and tactics values.
2. **Draft state manager**
   - Maintains Blue/Red picks and global bans only from confirmed visual state.
   - Validates all Icons are known, unique, and within the 5-pick / 10-ban draft limits.
   - Uses the live UI action label and 1/20 counter; does not assume an undocumented actor sequence.
   - Does not treat names visible in the available-Icon grid as confirmed picks or bans.
3. **Analysis API**
   - Python/FastAPI service.
   - Loads the supplied Patch 5.1 workbook data.
   - Computes explainable provisional pick/ban rankings and composition-based strategy hypotheses.
   - `/tactics/reference` exposes the eleven screenshot-observed controls and records which option lists are still unknown.
4. **History and evaluation**
   - Later store drafts, results, side, doctrines, and opponent identifiers.
   - Evaluate recommendation quality and calibrate prediction probabilities against actual picks and match outcomes.

## Data flow

`Android MediaProjection → on-device ML Kit OCR → ClimbScreenParser → overlay observation summary`

Future server-connected flow:

`Confirmed ObservationEvent → HTTPS analysis API → draft/strategy recommendation → Android dashboard`

## Current milestone boundary

The Android app now recognizes the two supplied screen families and extracts visible text locally. The supplied draft screenshot represents only action 1/20 (`Your ban`) and does not show a completed pick/ban state. Accordingly, the current parser reports visible Icon names but deliberately does not mutate confirmed picks or bans. More screenshots showing post-selection states and the opposing team's turns are needed to calibrate that logic.

The Python API is independently runnable and tested, but Android-to-server transport and live recommendation rendering are not connected yet. No image or OCR text leaves the phone in this build.

## Reliability safeguards

- Never treat a low-confidence OCR/vision guess as a confirmed pick or ban.
- Never interpret the Icon picker grid as the current draft history.
- If the draft UI is not recognized, display `Waiting for a recognizable Climb screen` rather than making a recommendation from stale state.
- Every recommendation carries evidence/reasons and a score type. Heuristic scores are never labelled win probabilities.
- No automated input events are sent to the game.
- Screen capture starts only after the user's explicit Android permission prompt and can be stopped by the user.
