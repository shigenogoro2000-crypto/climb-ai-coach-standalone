package com.climbcoach.app

/** Color-count classifier separated from Bitmap sampling so confidence rules are testable. */
object SideAccentClassifier {
    fun classify(bluePixels: Int, redPixels: Int, minimumPixels: Int = 12, minimumConfidence: Float = 0.76f): Pair<String, Float>? {
        if (bluePixels < 0 || redPixels < 0) return null
        val total = bluePixels + redPixels
        if (total < minimumPixels) return null
        val confidence = maxOf(bluePixels, redPixels).toFloat() / total
        if (confidence < minimumConfidence) return null
        return (if (bluePixels > redPixels) "blue" else "red") to confidence
    }
}
