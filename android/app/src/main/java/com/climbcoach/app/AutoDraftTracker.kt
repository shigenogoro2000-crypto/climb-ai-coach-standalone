package com.climbcoach.app

/** A draft action confirmed from a stable before/after picker-state change. */
data class ConfirmedDraftAction(
    val actionNumber: Int,
    val actor: Actor,
    val type: String,
    val icon: String,
    val confidence: Float
)

data class AutoDraftUpdate(
    val confirmed: ConfirmedDraftAction? = null,
    val detectedSide: String? = null,
    val sideConfidence: Float = 0f,
    val status: String = ""
)

/**
 * Conservative screen-state tracker.
 * A pick/ban is emitted only after the action counter advances and exactly one previously
 * visible Icon becomes absent or visibly dimmed, with the same candidate present in two OCR
 * samples. Ambiguous frames never change the confirmed draft.
 */
class AutoDraftTracker {
    private data class Pending(
        val completedAction: Int,
        val actor: Actor,
        val type: String,
        val baseline: ClimbScreenObservation,
        var candidate: String? = null,
        var stableSamples: Int = 0
    )

    private var previous: ClimbScreenObservation? = null
    private var pending: Pending? = null
    private var lastCommittedAction = 0
    private var waitingForDraftStart = false
    private var syncPaused = false
    private var newDraftStartSamples = 0
    private var pendingNewDraftReset = false
    private var finalActionBaseline: ClimbScreenObservation? = null
    private var finalActionCandidate: String? = null
    private var finalActionStableSamples = 0

    @Synchronized
    fun reset() {
        previous = null
        pending = null
        lastCommittedAction = 0
        waitingForDraftStart = false
        syncPaused = false
        newDraftStartSamples = 0
        pendingNewDraftReset = false
        finalActionBaseline = null
        finalActionCandidate = null
        finalActionStableSamples = 0
    }

    @Synchronized
    fun observe(current: ClimbScreenObservation): AutoDraftUpdate {
        if (current.screen != "draft") {
            previous = null
            pending = null
            return AutoDraftUpdate(
                detectedSide = current.detectedSide,
                sideConfidence = current.sideConfidence,
                status = "Draft screen not active."
            )
        }

        var confirmed: ConfirmedDraftAction? = null
        var status = "Watching the picker for a confirmed selection…"
        val currentNumber = current.actionNumber
        val oldBeforeReset = previous

        val possibleNewDraft = currentNumber == 1 && (
            pendingNewDraftReset || waitingForDraftStart || syncPaused ||
                (oldBeforeReset != null && oldBeforeReset.actionNumber != null && oldBeforeReset.actionNumber > 1) ||
                (oldBeforeReset == null && lastCommittedAction > 0)
            )
        if (possibleNewDraft) {
            pendingNewDraftReset = true
            newDraftStartSamples += 1
            previous = current
            if (newDraftStartSamples >= 2) {
                pending = null
                lastCommittedAction = 0
                finalActionBaseline = null
                finalActionCandidate = null
                finalActionStableSamples = 0
                waitingForDraftStart = false
                syncPaused = false
                newDraftStartSamples = 0
                pendingNewDraftReset = false
                return AutoDraftUpdate(
                    detectedSide = current.detectedSide,
                    sideConfidence = current.sideConfidence,
                    status = "New draft detected at action 1. Automatic tracking has reset."
                )
            }
            return AutoDraftUpdate(
                detectedSide = current.detectedSide,
                sideConfidence = current.sideConfidence,
                status = "Possible new draft at action 1/20. Verifying on a second screen sample…"
            )
        } else {
            if (pendingNewDraftReset && currentNumber != 1) waitingForDraftStart = true
            newDraftStartSamples = 0
            pendingNewDraftReset = false
        }

        if (previous == null && lastCommittedAction == 0 && currentNumber != null && currentNumber > 1) {
            waitingForDraftStart = true
            previous = current
            return AutoDraftUpdate(
                detectedSide = current.detectedSide,
                sideConfidence = current.sideConfidence,
                status = "Observer joined at action $currentNumber. Start a fresh draft and observe from action 1/20 for automatic synchronization."
            )
        }
        if (waitingForDraftStart) {
            previous = current
            return AutoDraftUpdate(
                detectedSide = current.detectedSide,
                sideConfidence = current.sideConfidence,
                status = "Waiting for the next draft to begin at action 1/20. No picks/bans will be inferred mid-draft."
            )
        }
        if (syncPaused) {
            previous = current
            return AutoDraftUpdate(
                detectedSide = current.detectedSide,
                sideConfidence = current.sideConfidence,
                status = "Automatic draft synchronization is paused after an ambiguous/missed action. Start a new draft at 1/20 to resume safely."
            )
        }
        // Action 20 may remain labelled 20/20 while the final Icon is selected. Preserve
        // the first frame of action 20 as a baseline so a same-counter dim/removal can be seen.
        if (currentNumber == 20 && oldBeforeReset?.actionNumber == 19 && current.draftPhase == "final_picks") {
            finalActionBaseline = current
            finalActionCandidate = null
            finalActionStableSamples = 0
        }

        val activePending = pending

        if (activePending != null) {
            if (currentNumber == activePending.completedAction + 1) {
                val candidates = inferChangedIcon(activePending.baseline, current)
                if (candidates.size == 1) {
                    val candidate = candidates.single()
                    if (activePending.candidate == candidate) {
                        activePending.stableSamples += 1
                    } else {
                        activePending.candidate = candidate
                        activePending.stableSamples = 1
                    }
                    status = "Confirming ${candidate}: stable ${activePending.stableSamples}/2…"
                    if (activePending.stableSamples >= 2 && activePending.completedAction > lastCommittedAction) {
                        confirmed = ConfirmedDraftAction(
                            actionNumber = activePending.completedAction,
                            actor = activePending.actor,
                            type = activePending.type,
                            icon = candidate,
                            confidence = confidenceFor(activePending.baseline, current, candidate)
                        )
                        lastCommittedAction = activePending.completedAction
                        pending = null
                        status = "Auto-confirmed action ${confirmed.actionNumber}: ${confirmed.actor.name} ${confirmed.type} ${confirmed.icon}."
                    }
                } else {
                    activePending.candidate = null
                    activePending.stableSamples = 0
                    status = if (candidates.isEmpty()) {
                        "Action advanced, but no unique unavailable Icon is visible yet. Waiting for clearer screen evidence; no action has been recorded."
                    } else {
                        "Action advanced, but ${candidates.size} Icons changed. Waiting for the screen to become unambiguous; no action has been recorded."
                    }
                }
            } else if (currentNumber != null && currentNumber > activePending.completedAction + 1) {
                pending = null
                syncPaused = true
                status = "The draft advanced before action ${activePending.completedAction} could be identified. Automatic synchronization is paused to avoid shifting the draft history."
            }
        }

        val old = previous
        if (!syncPaused && pending == null && confirmed == null && old?.actionNumber != null && currentNumber != null && currentNumber > old.actionNumber + 1) {
            syncPaused = true
            status = "Draft counter jumped from ${old.actionNumber} to $currentNumber. Automatic synchronization paused to avoid missing actions."
        }
        if (!syncPaused && pending == null && confirmed == null && old != null &&
            old.actionNumber != null && currentNumber == old.actionNumber + 1 &&
            old.actionNumber > lastCommittedAction
        ) {
            val actor = actorFrom(old.actorAction)
            val type = typeFrom(old)
            if (actor == null || type == null) {
                syncPaused = true
                status = "The action advanced, but its previous actor/type label was not readable. No action was recorded; automatic synchronization is paused."
            } else {
                pending = Pending(old.actionNumber, actor, type, old)
                val candidates = inferChangedIcon(old, current)
                if (candidates.size == 1) {
                    pending?.candidate = candidates.single()
                    pending?.stableSamples = 1
                    status = "Possible ${candidates.single()} ${type}; waiting for a second stable screen sample…"
                } else {
                    status = if (candidates.isEmpty()) {
                        "Action advanced. Looking for a unique changed Icon; no action has been recorded yet."
                    } else {
                        "Action advanced. ${candidates.size} Icons changed; waiting for an unambiguous selection."
                    }
                }
            }
        }

        if (confirmed == null && currentNumber == 20 && lastCommittedAction >= 19 && lastCommittedAction < 20) {
            val baseline = finalActionBaseline
            val finalActor = baseline?.let { actorFrom(it.actorAction) }
            if (baseline != null && finalActor != null) {
                val finalCandidates = inferChangedIcon(baseline, current)
                if (finalCandidates.size == 1) {
                    val candidate = finalCandidates.single()
                    if (candidate == finalActionCandidate) finalActionStableSamples += 1
                    else {
                        finalActionCandidate = candidate
                        finalActionStableSamples = 1
                    }
                    status = "Confirming final pick ${candidate}: stable ${finalActionStableSamples}/2…"
                    if (finalActionStableSamples >= 2) {
                        confirmed = ConfirmedDraftAction(
                            actionNumber = 20,
                            actor = finalActor,
                            type = "pick",
                            icon = candidate,
                            confidence = confidenceFor(baseline, current, candidate)
                        )
                        lastCommittedAction = 20
                        finalActionBaseline = null
                        finalActionCandidate = null
                        finalActionStableSamples = 0
                        status = "Auto-confirmed final action 20: ${finalActor.name} pick ${candidate}."
                    }
                } else {
                    finalActionCandidate = null
                    finalActionStableSamples = 0
                }
            }
        }

        previous = current
        return AutoDraftUpdate(
            confirmed = confirmed,
            detectedSide = current.detectedSide,
            sideConfidence = current.sideConfidence,
            status = status
        )
    }

    private fun actorFrom(label: String?): Actor? = when {
        label.isNullOrBlank() -> null
        label.contains("YOUR", ignoreCase = true) -> Actor.US
        label.contains("ENEMY", ignoreCase = true) -> Actor.THEM
        else -> null
    }

    private fun typeFrom(observation: ClimbScreenObservation): String? = when (observation.draftPhase) {
        "opening_bans", "second_bans" -> "ban"
        "first_picks", "final_picks" -> "pick"
        else -> when {
            observation.phaseLabel.equals("BAN PHASE", ignoreCase = true) -> "ban"
            observation.phaseLabel.equals("PICK PHASE", ignoreCase = true) -> "pick"
            else -> null
        }
    }

    private fun inferChangedIcon(before: ClimbScreenObservation, after: ClimbScreenObservation): Set<String> {
        if (!before.pickerEvidenceReliable || !after.pickerEvidenceReliable) return emptySet()
        val oldNames = before.visibleIcons.toSet()
        val newNames = after.visibleIcons.toSet()
        if (oldNames.size < 5 || newNames.size < 4) return emptySet()

        val commonNames = oldNames.intersect(newNames)
        val overlap = commonNames.size
        val continuity = overlap.toFloat() / oldNames.size.toFloat()
        val disappeared = oldNames - newNames
        // Avoid treating a scrolling/filter change or broad OCR failure as a selection.
        if (continuity < 0.65f) return emptySet()
        // A mostly uniform movement of the visible grid indicates scrolling/reflow, not a
        // confirmed selection. Prefer a missed auto-confirmation over recording a false pick.
        if (isLikelyPickerScroll(before, after, commonNames)) return emptySet()

        val dimmed = before.iconVisuals.keys.intersect(after.iconVisuals.keys).filter { name ->
            val old = before.iconVisuals[name] ?: return@filter false
            val now = after.iconVisuals[name] ?: return@filter false
            if (old.luminance < 0.10f || old.saturation < 0.08f) return@filter false
            // A black translucent selection mask can lower brightness without changing
            // saturation. Also allow a strong desaturation signal when brightness changes less.
            val darkOverlay = now.luminance < old.luminance * 0.58f &&
                now.saturation <= old.saturation * 1.15f
            val desaturated = now.saturation < old.saturation * 0.55f &&
                now.luminance < old.luminance * 0.90f
            darkOverlay || desaturated
        }.toSet()
        return disappeared + dimmed
    }


    /** Reject a mostly uniform movement of the visible card grid (usually a scroll). */
    private fun isLikelyPickerScroll(
        before: ClimbScreenObservation,
        after: ClimbScreenObservation,
        commonNames: Set<String>
    ): Boolean {
        val deltas = commonNames.mapNotNull { name ->
            val old = before.iconVisuals[name] ?: return@mapNotNull null
            val now = after.iconVisuals[name] ?: return@mapNotNull null
            if (!old.centerX.isFinite() || !old.centerY.isFinite() ||
                !now.centerX.isFinite() || !now.centerY.isFinite()) return@mapNotNull null
            (now.centerX - old.centerX) to (now.centerY - old.centerY)
        }
        if (deltas.size < 4) return false
        val medianDx = deltas.map { it.first }.sorted()[deltas.size / 2]
        val medianDy = deltas.map { it.second }.sorted()[deltas.size / 2]
        val movement = kotlin.math.hypot(medianDx.toDouble(), medianDy.toDouble()).toFloat()
        val typicalY = commonNames.mapNotNull { before.iconVisuals[it]?.centerY?.takeIf(Float::isFinite) }
            .sorted().let { if (it.isEmpty()) 800f else it[it.size / 2] }
        val minimumMovement = maxOf(18f, typicalY * 0.02f)
        if (movement < minimumMovement) return false
        val tolerance = maxOf(8f, typicalY * 0.008f)
        val uniform = deltas.count { (dx, dy) ->
            kotlin.math.hypot((dx - medianDx).toDouble(), (dy - medianDy).toDouble()).toFloat() <= tolerance
        }
        return uniform.toFloat() / deltas.size >= 0.60f
    }

    private fun confidenceFor(before: ClimbScreenObservation, after: ClimbScreenObservation, icon: String): Float {
        if (icon in before.visibleIcons && icon !in after.visibleIcons) return 0.94f
        val old = before.iconVisuals[icon]
        val now = after.iconVisuals[icon]
        if (old != null && now != null) {
            val luminanceDrop = (1f - now.luminance / old.luminance.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val saturationDrop = (1f - now.saturation / old.saturation.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            return (0.80f + maxOf(luminanceDrop, saturationDrop) * 0.12f).coerceAtMost(0.92f)
        }
        return 0.82f
    }
}
