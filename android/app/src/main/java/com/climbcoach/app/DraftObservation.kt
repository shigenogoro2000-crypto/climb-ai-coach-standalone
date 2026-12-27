package com.climbcoach.app

/** OCR geometry in screenshot pixel coordinates. Kept platform-neutral for tracker tests. */
data class OcrLineBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/** Mean visual statistics for the portrait area above an Icon's OCR name label. */
data class IconVisual(
    val luminance: Float,
    val saturation: Float,
    val centerX: Float = Float.NaN,
    val centerY: Float = Float.NaN
)

data class ClimbScreenObservation(
    val screen: String,
    val phaseLabel: String? = null,
    val draftPhase: String? = null,
    val actionNumber: Int? = null,
    val totalActions: Int? = null,
    val actorAction: String? = null,
    val timerSeconds: Int? = null,
    val visibleIcons: List<String> = emptyList(),
    val pickerEvidenceReliable: Boolean = false,
    val iconVisuals: Map<String, IconVisual> = emptyMap(),
    val detectedSide: String? = null,
    val sideConfidence: Float = 0f,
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
        pickerEvidenceReliable.toString(),
        detectedSide.orEmpty(),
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
            detectedSide?.let { append("\nDetected your side: ${it.uppercase()} (${(sideConfidence * 100).toInt()}%)") }
            if (visibleIcons.isNotEmpty()) append("\nVisible picker Icons: ${visibleIcons.joinToString(", ")}")
        }
        "tactics" -> buildString {
            append("CLIMB TEAM TACTICS DETECTED")
            if (tactics.isEmpty()) append("\nReading the eleven tactic values…")
            else tactics.forEach { (key, value) -> append("\n${key}: ${value}") }
        }
        else -> "Waiting for a recognizable Climb draft or team-tactics screen."
    }
}
