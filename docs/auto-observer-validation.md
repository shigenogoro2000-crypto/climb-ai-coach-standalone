# Automatic observer validation — v0.5.0

## Implemented in source

- Screen capture with Android MediaProjection consent.
- ML Kit OCR reads Climb's phase label, `x/20` action counter, `Your/Enemy ban/pick` label and Icon card labels.
- Blue/Red side is inferred from the colored accent beside the OCR line containing `You`; two consecutive high-confidence observations are required before a side is accepted or changed.
- When the counter advances, the tracker compares the prior and current picker states. It accepts exactly one Icon that disappears or becomes strongly dimmed, provided the same candidate appears in two consecutive OCR samples.
- The final `20/20` pick is handled as a same-counter visual transition after action 19 has been confirmed.
- The overlay records the confirmed action and recalculates local draft recommendations. It never taps or submits picks/bans.
- Manual side correction and draft correction controls remain available.

## Fail-safe conditions

The tracker will not auto-record an action when:

- It starts observing after action 1 and does not know the earlier draft history.
- The action counter jumps past the next expected action.
- The actor label or ban/pick phase is unreadable.
- Fewer than five Icon names are visible in the baseline or fewer than four remain in the current picker sample.
- More than one Icon appears to change.
- The picker is moving uniformly (likely a scroll) or the OCR geometry is missing.
- A stable unique candidate cannot be identified in two OCR samples.

In these cases, the app pauses automatic synchronization and leaves manual correction tools available.

## Automated tests performed

Fourteen JVM unit tests cover:

- Single disappeared Icon confirmation.
- Strong portrait dimming, including a dark mask that preserves saturation.
- Multiple changes and weak OCR evidence.
- Scrolling/reflow rejection.
- Action 20/20 confirmation while the counter remains at 20.
- Starting observation mid-draft and waiting for a new 1/20 sequence.
- Draft action number and phase validation.
- Blue/Red color dominance and two-frame stabilization.

The Python reference backend test suite also passes seven tests. Android parser source compiles against minimal local Android graphics stubs. A complete Android Gradle build was not run in this environment because the Android SDK/Gradle toolchain is not installed here; GitHub Actions performs that build.

## Physical-device calibration still required

The supplied game screenshot is a pre-selection ban screen. It establishes the visible labels, role filters, user-panel accent, and Icon grid, but it does not show how Climb renders a confirmed ban or pick. Therefore the disappearance/dimming detector is implemented and unit-tested against simulated screen states, but not yet validated against actual post-selection screenshots on the itel P70. Keep the `All` filter selected, do not scroll during confirmation, and keep the overlay collapsed while the picker is visible. If the game does not remove or visibly dim a selected Icon, the tracker will safely pause rather than infer it.
