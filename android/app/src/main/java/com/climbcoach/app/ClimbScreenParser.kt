package com.climbcoach.app

/**
 * Climb-specific parser for on-device OCR text.
 *
 * It recognizes visible screen/action labels and known Icon names. It deliberately does
 * NOT convert the visible Icon picker grid into confirmed picks or bans: those require
 * separate visual-state confirmation after the player makes a selection.
 */
data class ClimbScreenObservation(
    val screen: String,
    val phaseLabel: String? = null,
    val draftPhase: String? = null,
    val actionNumber: Int? = null,
    val totalActions: Int? = null,
    val actorAction: String? = null,
    val timerSeconds: Int? = null,
    val visibleIcons: List<String> = emptyList(),
    val tactics: Map<String, String> = emptyMap(),
    val rawText: String = ""
) {
    fun signature(): String = listOf(
        screen,
        phaseLabel.orEmpty(),
        draftPhase.orEmpty(),
        actionNumber?.toString().orEmpty(),
        actorAction.orEmpty(),
        timerSeconds?.toString().orEmpty(),
        visibleIcons.joinToString(","),
        tactics.toSortedMap().entries.joinToString("|") { "${it.key}=${it.value}" }
    ).joinToString(";")

    fun dashboardSummary(): String = when (screen) {
        "draft" -> buildString {
            append("CLIMB DRAFT DETECTED")
            phaseLabel?.let { append("\n$it") }
            if (actionNumber != null && totalActions != null) append(" · Action $actionNumber/$totalActions")
            draftPhase?.let { append(" · $it") }
            actorAction?.let { append("\n$it") }
            timerSeconds?.let { append(" · ${it}s remaining") }
            if (visibleIcons.isNotEmpty()) append("\nVisible Icon labels: ${visibleIcons.joinToString(", ")}")
            append("\nVisible labels are not treated as confirmed picks/bans.")
        }
        "tactics" -> buildString {
            append("CLIMB TEAM TACTICS DETECTED")
            if (tactics.isEmpty()) append("\nReading the eleven tactic values…")
            else tactics.forEach { (key, value) -> append("\n${key}: ${value}") }
            append("\nThese are observed settings, not AI recommendations.")
        }
        else -> "Waiting for a recognizable Climb draft or team-tactics screen."
    }
}

class ClimbScreenParser(iconNames: List<String>) {
    private val icons = iconNames.distinct().sortedByDescending { it.length }

    private val tacticLabels = linkedMapOf(
        "Lane focus" to "Lane focus",
        "Wildlands priority" to "Wildlands priority",
        "Combat strategy" to "Combat strategy",
        "Relic priority" to "Relic priority",
        "Relic tactic" to "Relic tactic",
        "Titan tactic" to "Titan tactic",
        "Objective combat" to "Objective combat",
        "Titan buff" to "Titan buff",
        "Tower tactics" to "Tower tactics",
        "Defending" to "Defending",
        "End game" to "End game"
    )

    fun parse(ocrText: String): ClimbScreenObservation {
        val text = ocrText.replace('\u00A0', ' ')
        val upper = text.uppercase()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val tacticsScreen = upper.contains("TEAM TACTICS") ||
            (upper.contains("LANE FOCUS") && upper.contains("WILDLANDS PRIORITY"))
        val draftScreen = upper.contains("BAN PHASE") || upper.contains("PICK PHASE") ||
            upper.contains("YOUR BAN") || upper.contains("YOUR PICK") ||
            upper.contains("SELECT AN ICON TO BAN") || upper.contains("SELECT AN ICON TO PICK")

        if (tacticsScreen) {
            return ClimbScreenObservation(
                screen = "tactics",
                tactics = extractTactics(lines),
                rawText = text
            )
        }
        if (draftScreen) {
            val phase = when {
                upper.contains("BAN PHASE") -> "BAN PHASE"
                upper.contains("PICK PHASE") -> "PICK PHASE"
                upper.contains("YOUR BAN") -> "BAN PHASE"
                upper.contains("YOUR PICK") -> "PICK PHASE"
                else -> null
            }
            val actionMatch = Regex("(?i)\\b(\\d{1,2})\\s*/\\s*(20)\\b").find(text)
            val timer = Regex("(?i)\\b(\\d{1,2})\\s*s\\b").find(text)?.groupValues?.get(1)?.toIntOrNull()
            val actionNumber = actionMatch?.groupValues?.get(1)?.toIntOrNull()
            val draftPhase = when {
                actionNumber != null && actionNumber in 1..6 -> "opening_bans"
                actionNumber != null && actionNumber in 7..12 -> "first_picks"
                actionNumber != null && actionNumber in 13..16 -> "second_bans"
                actionNumber != null && actionNumber in 17..20 -> "final_picks"
                else -> null
            }
            val actor = listOf("YOUR BAN", "ENEMY BAN", "YOUR PICK", "ENEMY PICK")
                .firstOrNull { upper.contains(it) }
            val visible = icons.filter { name ->
                Regex("(?i)\\b${Regex.escape(name)}\\b").containsMatchIn(text)
            }
            return ClimbScreenObservation(
                screen = "draft",
                phaseLabel = phase,
                draftPhase = draftPhase,
                actionNumber = actionNumber,
                totalActions = actionMatch?.groupValues?.get(2)?.toIntOrNull(),
                actorAction = actor,
                timerSeconds = timer,
                visibleIcons = visible,
                rawText = text
            )
        }
        return ClimbScreenObservation(screen = "unknown", rawText = text)
    }

    private fun textForOptions(lines: List<String>): String = lines.joinToString(" ")

    private fun extractTactics(lines: List<String>): Map<String, String> {
        // In the expanded selector screenshot, control labels are rendered in all-caps
        // headings above multiple options. OCR cannot identify which chip is highlighted,
        // so do not mistake the first option for the selected value.
        val expandedSelectorVisible = lines.any { line ->
            tacticLabels.keys.any { label -> line.equals(label.uppercase(), ignoreCase = false) }
        } || listOf(
            listOf("Frontline/Central", "Central/Flank", "All"),
            listOf("Ganking", "Farming", "Invading"),
            listOf("Hard engage", "Poke", "Wait for numbers"),
            listOf("Always", "Never", "Flexible")
        ).any { optionGroup ->
            optionGroup.count { option ->
                Regex("(?i)\\b${Regex.escape(option)}\\b").containsMatchIn(textForOptions(lines))
            } >= 2
        }
        if (expandedSelectorVisible) return emptyMap()

        val found = linkedMapOf<String, String>()
        tacticLabels.forEach { (label, outputName) ->
            val line = lines.firstOrNull { it.contains(label, ignoreCase = true) }
            if (line != null) {
                val labelIndex = line.indexOf(label, ignoreCase = true)
                val value = line.substring(labelIndex + label.length).trim().trimStart(':', '-', '–', '—')
                // Only a same-line label/value pair is accepted as the currently selected
                // summary. In expanded selector mode, the next line is merely an option,
                // not proof that it is selected.
                if (value.isNotBlank()) found[outputName] = value
            }
        }
        return found
    }
}
