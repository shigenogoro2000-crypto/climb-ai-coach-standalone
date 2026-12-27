package com.climbcoach.app

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/** Climb-specific OCR and lightweight visual-state parser. */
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

    fun parse(
        ocrText: String,
        linesWithBounds: List<OcrLineBox> = emptyList(),
        bitmap: Bitmap? = null
    ): ClimbScreenObservation {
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
        if (!draftScreen) return ClimbScreenObservation(screen = "unknown", rawText = text)

        val phase = when {
            upper.contains("BAN PHASE") -> "BAN PHASE"
            upper.contains("PICK PHASE") -> "PICK PHASE"
            upper.contains("YOUR BAN") || upper.contains("ENEMY BAN") -> "BAN PHASE"
            upper.contains("YOUR PICK") || upper.contains("ENEMY PICK") -> "PICK PHASE"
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

        val visible = linkedSetOf<String>()
        val visualMap = linkedMapOf<String, IconVisual>()
        val frame = bitmap
        if (linesWithBounds.isNotEmpty()) {
            linesWithBounds.forEach { line ->
                // Only names in the lower picker grid count as availability evidence.
                if (frame != null && line.centerY <= frame.height * 0.50f) return@forEach
                val hero = matchIconName(line.text) ?: return@forEach
                visible.add(hero)
                if (frame != null) samplePortrait(frame, line)?.let { visualMap[hero] = it }
            }
        }
        // Four names are sufficient after one Icon is removed from a five-card filtered view;
        // the tracker separately requires at least five names in its pre-action baseline.
        val pickerGeometryReliable = frame != null && linesWithBounds.isNotEmpty() && visible.size >= 4
        if (visible.isEmpty()) {
            icons.filterTo(visible) { name ->
                Regex("(?i)\\b${Regex.escape(name)}\\b").containsMatchIn(text)
            }
        }

        val sideHint = if (frame != null) detectUserSide(frame, linesWithBounds) else null
        return ClimbScreenObservation(
            screen = "draft",
            phaseLabel = phase,
            draftPhase = draftPhase,
            actionNumber = actionNumber,
            totalActions = actionMatch?.groupValues?.get(2)?.toIntOrNull(),
            actorAction = actor,
            timerSeconds = timer,
            visibleIcons = visible.toList(),
            pickerEvidenceReliable = pickerGeometryReliable,
            iconVisuals = visualMap,
            detectedSide = sideHint?.first,
            sideConfidence = sideHint?.second ?: 0f,
            rawText = text
        )
    }

    private fun matchIconName(line: String): String? {
        return icons.firstOrNull { name ->
            Regex("(?i)\\b${Regex.escape(name)}\\b").containsMatchIn(line)
        }
    }

    /**
     * On the supplied 720x1600 draft screenshot, each card's portrait sits above its
     * printed Icon name. Crop relative to the OCR name box so different resolutions work.
     */
    private fun samplePortrait(bitmap: Bitmap, label: OcrLineBox): IconVisual? {
        val scale = bitmap.width / 720f
        val size = (bitmap.width * 0.095f).toInt().coerceAtLeast(28)
        val centerX = label.centerX.toInt()
        val centerY = (label.top - 48f * scale).toInt()
        val left = (centerX - size / 2).coerceIn(0, bitmap.width - 1)
        val top = (centerY - size / 2).coerceIn(0, bitmap.height - 1)
        val right = (left + size).coerceAtMost(bitmap.width)
        val bottom = (top + size).coerceAtMost(bitmap.height)
        if (right - left < size / 2 || bottom - top < size / 2) return null

        var luminance = 0.0
        var saturation = 0.0
        var count = 0
        val step = max(2, size / 24)
        for (y in top until bottom step step) {
            for (x in left until right step step) {
                val color = bitmap.getPixel(x, y)
                val r = Color.red(color) / 255f
                val g = Color.green(color) / 255f
                val b = Color.blue(color) / 255f
                val hi = max(r, max(g, b))
                val lo = min(r, min(g, b))
                luminance += 0.2126 * r + 0.7152 * g + 0.0722 * b
                saturation += if (hi <= 0.001f) 0.0 else ((hi - lo) / hi).toDouble()
                count++
            }
        }
        if (count == 0) return null
        return IconVisual(
            (luminance / count).toFloat(),
            (saturation / count).toFloat(),
            centerX = label.centerX,
            centerY = centerY.toFloat()
        )
    }

    /**
     * The user panel's left accent in the supplied UI is blue for Blue side and red for
     * Red side. Locate the OCR line containing "You", then sample that panel's accent.
     * A weak/ambiguous color returns null rather than guessing.
     */
    private fun detectUserSide(bitmap: Bitmap, labels: List<OcrLineBox>): Pair<String, Float>? {
        val you = labels.firstOrNull { Regex("(?i)\\byou\\b").containsMatchIn(it.text) } ?: return null
        val scale = bitmap.width / 720f
        // The supplied 720px screenshot's blue/red accent is a narrow inner strip around x=32.
        // Avoid the adjacent red outer border by sampling only five scaled pixels.
        val xCenter = (bitmap.width * 0.04445f).toInt()
        val xStart = (xCenter - 2 * scale).toInt().coerceAtLeast(0)
        val xEnd = (xCenter + 2 * scale).toInt().coerceAtMost(bitmap.width - 1)
        val yStart = (you.top - 45 * scale).toInt().coerceAtLeast(0)
        val yEnd = (you.bottom + 155 * scale).toInt().coerceAtMost(bitmap.height - 1)
        var blue = 0
        var red = 0
        for (y in yStart..yEnd step max(1, (2 * scale).toInt())) {
            for (x in xStart..xEnd) {
                val color = bitmap.getPixel(x, y)
                val r = Color.red(color)
                val g = Color.green(color)
                val b = Color.blue(color)
                if (b > 90 && b > r * 1.15 && b > g * 1.05) blue++
                if (r > 90 && r > g * 1.05 && r > b * 1.15) red++
            }
        }
        return SideAccentClassifier.classify(blue, red)
    }

    private fun extractTactics(lines: List<String>): Map<String, String> {
        val expandedSelectorVisible = lines.any { line ->
            tacticLabels.keys.any { label -> line.equals(label.uppercase(), ignoreCase = false) }
        } || listOf(
            listOf("Frontline/Central", "Central/Flank", "All"),
            listOf("Ganking", "Farming", "Invading"),
            listOf("Hard engage", "Poke", "Wait for numbers"),
            listOf("Always", "Never", "Flexible")
        ).any { optionGroup ->
            optionGroup.count { option ->
                Regex("(?i)\\b${Regex.escape(option)}\\b").containsMatchIn(lines.joinToString(" "))
            } >= 2
        }
        if (expandedSelectorVisible) return emptyMap()

        val found = linkedMapOf<String, String>()
        tacticLabels.forEach { (label, outputName) ->
            val line = lines.firstOrNull { it.contains(label, ignoreCase = true) }
            if (line != null) {
                val labelIndex = line.indexOf(label, ignoreCase = true)
                val value = line.substring(labelIndex + label.length).trim().trimStart(':', '-', '–', '—')
                if (value.isNotBlank()) found[outputName] = value
            }
        }
        return found
    }
}
