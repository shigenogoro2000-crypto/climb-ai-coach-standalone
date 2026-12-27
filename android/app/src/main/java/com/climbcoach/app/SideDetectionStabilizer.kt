package com.climbcoach.app

/** Requires repeated, high-confidence color readings before changing the detected team side. */
class SideDetectionStabilizer(
    private val requiredSamples: Int = 2,
    private val minimumConfidence: Float = 0.76f
) {
    private var candidateSide: String? = null
    private var candidateSamples = 0
    private var confidenceTotal = 0f
    private var confirmed: Pair<String, Float>? = null

    init {
        require(requiredSamples >= 1) { "requiredSamples must be at least 1" }
        require(minimumConfidence in 0f..1f) { "minimumConfidence must be between 0 and 1" }
    }

    @Synchronized
    fun observe(side: String?, confidence: Float): Pair<String, Float>? {
        val normalized = side?.lowercase()?.takeIf { it == "blue" || it == "red" }
        if (normalized == null || confidence < minimumConfidence) {
            candidateSide = null
            candidateSamples = 0
            confidenceTotal = 0f
            return confirmed
        }

        if (candidateSide == normalized) {
            candidateSamples += 1
            confidenceTotal += confidence.coerceIn(0f, 1f)
        } else {
            candidateSide = normalized
            candidateSamples = 1
            confidenceTotal = confidence.coerceIn(0f, 1f)
        }

        if (candidateSamples >= requiredSamples) {
            confirmed = normalized to (confidenceTotal / candidateSamples).coerceIn(0f, 1f)
        }
        return confirmed
    }
}
