package com.climbcoach.app

import org.junit.Assert.*
import org.junit.Test

class AutoDraftTrackerTest {
    private val names = listOf("Aegis", "Titan", "Thorn", "Anchor", "Bastion", "Gorehorn")
    private val baselineVisuals = names.associateWith { IconVisual(0.62f, 0.55f) }

    private fun firstBanObservation() = ClimbScreenObservation(
        screen = "draft", phaseLabel = "BAN PHASE", draftPhase = "opening_bans",
        actionNumber = 1, totalActions = 20, actorAction = "YOUR BAN",
        visibleIcons = names, pickerEvidenceReliable = true, iconVisuals = baselineVisuals
    )

    @Test fun confirmsOneDisappearedIconAfterTwoStableFrames() {
        val before = firstBanObservation()
        val after = before.copy(
            actionNumber = 2, actorAction = "ENEMY BAN",
            visibleIcons = names - "Anchor",
            iconVisuals = baselineVisuals - "Anchor"
        )
        val tracker = AutoDraftTracker()
        assertNull(tracker.observe(before).confirmed)
        assertNull(tracker.observe(after).confirmed)
        val confirmed = tracker.observe(after).confirmed
        assertNotNull(confirmed)
        assertEquals("Anchor", confirmed?.icon)
        assertEquals(1, confirmed?.actionNumber)
        assertEquals(Actor.US, confirmed?.actor)
        assertEquals("ban", confirmed?.type)
    }

    @Test fun confirmsOneDimmedIconAfterTwoStableFrames() {
        val before = firstBanObservation()
        val visuals = baselineVisuals.toMutableMap().apply {
            put("Titan", IconVisual(0.18f, 0.12f))
        }
        val after = before.copy(actionNumber = 2, actorAction = "ENEMY BAN", iconVisuals = visuals)
        val tracker = AutoDraftTracker()
        tracker.observe(before)
        tracker.observe(after)
        assertEquals("Titan", tracker.observe(after).confirmed?.icon)
    }


    @Test fun confirmsStrongDarkOverlayEvenWhenSaturationIsPreserved() {
        val before = firstBanObservation()
        val visuals = baselineVisuals.toMutableMap().apply {
            put("Titan", IconVisual(0.25f, 0.55f))
        }
        val after = before.copy(actionNumber = 2, actorAction = "ENEMY BAN", iconVisuals = visuals)
        val tracker = AutoDraftTracker()
        tracker.observe(before)
        tracker.observe(after)
        assertEquals("Titan", tracker.observe(after).confirmed?.icon)
    }

    @Test fun doesNotGuessWhenMultipleIconsChange() {
        val before = firstBanObservation()
        val after = before.copy(
            actionNumber = 2,
            visibleIcons = names - setOf("Anchor", "Titan"),
            iconVisuals = baselineVisuals - setOf("Anchor", "Titan")
        )
        val tracker = AutoDraftTracker()
        tracker.observe(before)
        assertNull(tracker.observe(after).confirmed)
        assertNull(tracker.observe(after).confirmed)
    }

    @Test fun doesNotConfirmWithoutPickerGeometry() {
        val before = firstBanObservation().copy(pickerEvidenceReliable = false)
        val after = before.copy(actionNumber = 2, visibleIcons = names - "Anchor")
        val tracker = AutoDraftTracker()
        tracker.observe(before)
        assertNull(tracker.observe(after).confirmed)
        assertNull(tracker.observe(after).confirmed)
    }

    @Test fun doesNotConfirmAfterUniformPickerScroll() {
        val positions = names.mapIndexed { index, name ->
            name to IconVisual(0.62f, 0.55f, 100f + index * 80f, 900f + (index / 5) * 90f)
        }.toMap()
        val before = firstBanObservation().copy(iconVisuals = positions)
        val shifted = positions.mapValues { (_, v) -> v.copy(centerY = v.centerY + 50f) }.toMutableMap()
        shifted["Valkyr"] = IconVisual(0.62f, 0.55f, 580f, 1000f)
        val after = before.copy(
            actionNumber = 2,
            visibleIcons = (names - "Anchor") + "Valkyr",
            iconVisuals = shifted - "Anchor"
        )
        val tracker = AutoDraftTracker()
        tracker.observe(before)
        assertNull(tracker.observe(after).confirmed)
        assertNull(tracker.observe(after).confirmed)
    }




    @Test fun doesNotConfirmSingleMissingNameWhenRemainingGridMovesUniformly() {
        val positions = names.mapIndexed { index, name ->
            name to IconVisual(0.62f, 0.55f, 100f + index * 80f, 900f + (index / 5) * 90f)
        }.toMap()
        val before = firstBanObservation().copy(iconVisuals = positions)
        val shifted = positions.mapValues { (_, visual) -> visual.copy(centerY = visual.centerY + 50f) }
        val after = before.copy(
            actionNumber = 2,
            visibleIcons = names - "Anchor",
            iconVisuals = shifted - "Anchor"
        )
        val tracker = AutoDraftTracker()
        tracker.observe(before)
        assertNull(tracker.observe(after).confirmed)
        assertNull(tracker.observe(after).confirmed)
    }

    @Test fun confirmsFinalPickWhenCounterRemainsAtTwentyOfTwenty() {
        val tracker = AutoDraftTracker()
        val allNames = (1..24).map { "Icon$it" }
        var available = allNames

        fun actionObservation(number: Int, availableNames: List<String>): ClimbScreenObservation {
            val actionLabel = if (number % 2 == 1) "YOUR" else "ENEMY"
            val actionType = if (number <= 6 || number in 13..16) "BAN" else "PICK"
            val phase = when {
                number <= 6 -> "opening_bans"
                number <= 12 -> "first_picks"
                number <= 16 -> "second_bans"
                else -> "final_picks"
            }
            return ClimbScreenObservation(
                screen = "draft",
                phaseLabel = if (actionType == "BAN") "BAN PHASE" else "PICK PHASE",
                draftPhase = phase,
                actionNumber = number,
                totalActions = 20,
                actorAction = "$actionLabel $actionType",
                visibleIcons = availableNames,
                pickerEvidenceReliable = true,
                iconVisuals = availableNames.associateWith { IconVisual(0.62f, 0.55f) }
            )
        }

        tracker.observe(actionObservation(1, available))
        for (action in 1..18) {
            val selected = "Icon$action"
            available = available - selected
            val nextObservation = actionObservation(action + 1, available)
            tracker.observe(nextObservation)
            val confirmed = tracker.observe(nextObservation).confirmed
            assertEquals(action, confirmed?.actionNumber)
            assertEquals(selected, confirmed?.icon)
        }

        // Action 19 advances to 20/20. The counter then stays at 20 while the final pick is made.
        available = available - "Icon19"
        val actionTwenty = actionObservation(20, available)
        tracker.observe(actionTwenty)
        assertEquals(19, tracker.observe(actionTwenty).confirmed?.actionNumber)

        val finalPickScreen = actionTwenty.copy(
            visibleIcons = actionTwenty.visibleIcons - "Icon20",
            iconVisuals = actionTwenty.iconVisuals - "Icon20"
        )
        assertNull(tracker.observe(finalPickScreen).confirmed)
        val finalPick = tracker.observe(finalPickScreen).confirmed
        assertEquals(20, finalPick?.actionNumber)
        assertEquals(Actor.THEM, finalPick?.actor)
        assertEquals("pick", finalPick?.type)
        assertEquals("Icon20", finalPick?.icon)
    }

    @Test fun waitsForActionOneWhenObserverStartsMidDraft() {
        val tracker = AutoDraftTracker()
        val midDraft = firstBanObservation().copy(actionNumber = 4)
        assertTrue(tracker.observe(midDraft).status.contains("joined at action 4"))
        val later = midDraft.copy(actionNumber = 5, visibleIcons = names - "Anchor")
        assertNull(tracker.observe(later).confirmed)
        assertNull(tracker.observe(later).confirmed)
        val freshDraft = firstBanObservation()
        assertTrue(tracker.observe(freshDraft).status.contains("Possible new draft"))
        assertTrue(tracker.observe(freshDraft).status.contains("New draft detected"))
    }

    @Test fun draftStateRejectsUnexpectedActionNumberAndWrongPhase() {
        val state = DraftState()
        assertNotNull(state.recordObserved(2, Actor.US, "ban", "Anchor"))
        assertNotNull(state.recordObserved(1, Actor.US, "pick", "Anchor"))
        assertNull(state.recordObserved(1, Actor.US, "ban", "Anchor"))
    }
}
