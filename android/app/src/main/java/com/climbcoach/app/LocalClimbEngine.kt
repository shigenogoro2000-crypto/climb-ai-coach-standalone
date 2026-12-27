package com.climbcoach.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/**
 * Lightweight, deterministic on-device implementation of the v0.3 Python draft engine.
 * All scores are relative heuristic rankings, never win probabilities.
 */
class LocalClimbEngine(context: Context) {
    private data class Hero(val data: JSONObject) {
        val name: String get() = data.optString("Hero")
        fun value(field: String): Any? {
            val raw = data.opt(field) ?: return null
            if (raw == JSONObject.NULL) return null
            if (raw is String && (raw == "—" || raw == "-" || raw.isBlank())) return null
            return raw
        }
        fun number(field: String, default: Double = 0.0): Double = (value(field) as? Number)?.toDouble() ?: default
        fun text(field: String, default: String = "Unknown"): String = value(field)?.toString() ?: default
        val roles: List<String> get() = listOf(text("Primary Role", ""), text("Secondary Role", ""))
            .filter { it in ROLES }.distinct()
    }

    private data class Ranked(
        val name: String,
        val score: Double,
        val reasons: List<String>,
        val role: String = ""
    )

    private val heroes: LinkedHashMap<String, Hero> = loadHeroes(context)

    private fun loadHeroes(context: Context): LinkedHashMap<String, Hero> {
        val json = context.assets.open("heroes_patch_5_1.json").bufferedReader().use { it.readText() }
        val rows = JSONArray(json)
        val result = linkedMapOf<String, Hero>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val hero = Hero(row)
            if (hero.name.isNotBlank()) result[hero.name] = hero
        }
        return result
    }

    fun analyze(
        ourSide: String,
        actingSide: String,
        actionType: String,
        bluePicks: List<String>,
        redPicks: List<String>,
        bans: List<String>,
        complete: Boolean
    ): String {
        val side = ourSide.lowercase(Locale.US)
        val acting = actingSide.lowercase(Locale.US)
        require(side == "blue" || side == "red") { "Choose Blue or Red side." }
        require(acting == "blue" || acting == "red") { "Unknown acting side." }
        validate(bluePicks, redPicks, bans)
        if (complete) return strategy(bluePicks, redPicks, side)
        require(actionType == "pick" || actionType == "ban") { "Unknown draft action." }

        val ourPicks = if (side == "blue") bluePicks else redPicks
        val enemyPicks = if (side == "blue") redPicks else bluePicks
        val unavailable = (bluePicks + redPicks + bans).toSet()
        val recommendations = if (actionType == "pick") rankPicks(ourPicks, unavailable, 5)
            else rankBans(unavailable, enemyPicks, 5)
        val enemyCandidates = if (actionType == "pick") rankPicks(enemyPicks, unavailable, 3)
            else rankBans(unavailable, ourPicks, 3)
        val direction = inferOpponentDirection(enemyPicks)

        val out = StringBuilder()
        out.append("LOCAL ANALYSIS · PATCH 5.1\n")
        out.append("Next action: ${actionType.uppercase(Locale.US)} · ${if (acting == side) "your turn" else "opponent turn"}\n")
        val best = recommendations.firstOrNull()
        if (best != null) {
            out.append("\nYOUR BEST ${actionType.uppercase(Locale.US)}: ${best.name}\n")
            out.append("Heuristic score: ${fmt(best.score)} / 100 (not win %)\n")
            best.reasons.take(3).forEach { out.append("• $it\n") }
            if (recommendations.size > 1) {
                out.append("Alternatives: ")
                out.append(recommendations.drop(1).take(3).joinToString { "${it.name} (${fmt(it.score)})" })
                out.append("\n")
            }
        } else out.append("No legal candidate found. Check the recorded draft.\n")

        out.append("\nENEMY NEXT-ACTION CANDIDATES\n")
        if (enemyCandidates.isEmpty()) out.append("No candidates available.\n")
        else enemyCandidates.forEachIndexed { index, item ->
            out.append("${index + 1}. ${item.name} · ${fmt(item.score)} (heuristic)\n")
        }
        out.append("\nENEMY COMPOSITION READ\n")
        out.append(direction.first)
        out.append("\n")
        out.append(direction.second)
        out.append("\n\nLimits: candidate rankings use workbook meta/role/composition fields. They are not calibrated probabilities or direct hero-vs-hero counters.")
        return out.toString()
    }

    private fun validate(blue: List<String>, red: List<String>, bans: List<String>) {
        val all = blue + red + bans
        val unknown = all.filter { it !in heroes }.distinct()
        require(unknown.isEmpty()) { "Unknown Icon(s): ${unknown.joinToString()}" }
        require(all.size == all.toSet().size) { "An Icon can only appear once across both teams and all bans." }
        require(blue.size <= 5 && red.size <= 5 && bans.size <= 10) { "Draft exceeds the 5-pick-per-team / 10-ban limits." }
    }

    private fun meta(hero: Hero): Pair<Double, String> {
        val games = hero.number("Games").toInt().coerceAtLeast(0)
        val rates = listOf("Patch 5.1 WR" to 0.55, "Recent WR" to 0.25, "Overall WR" to 0.20)
            .mapNotNull { (field, weight) ->
                val rate = hero.value(field) as? Number ?: return@mapNotNull null
                val reliability = if (games > 0) games.toDouble() / (games + 20.0) else 0.0
                (0.50 + (rate.toDouble() - 0.50) * reliability) to weight
            }
        if (rates.isEmpty()) return 50.0 to "No usable win-rate sample in the workbook"
        val weight = rates.sumOf { it.second }
        val wr = rates.sumOf { it.first * it.second } / weight
        return (50.0 + (wr - 0.50) * 100.0) to "Sample-adjusted workbook win-rate signal; $games games"
    }

    private fun roleCoverage(names: List<String>): Pair<Int, List<String>> {
        val selected = names.mapNotNull { heroes[it] }
        var bestCount = 0
        var bestRoles = emptySet<String>()
        fun walk(index: Int, used: Set<String>) {
            if (index == selected.size) {
                if (used.size > bestCount) { bestCount = used.size; bestRoles = used }
                return
            }
            walk(index + 1, used)
            selected[index].roles.forEach { role -> if (role !in used) walk(index + 1, used + role) }
        }
        walk(0, emptySet())
        return bestCount to ROLES.filter { it !in bestRoles }
    }

    private val balanceFields = listOf(
        "Initiation", "Crowd Control", "Durability", "Damage", "Mobility",
        "Teamfight Impact", "Lane Strength", "Scaling", "Peel / Protection"
    )
    private val targets = mapOf(
        "Initiation" to 3.2, "Crowd Control" to 3.2, "Durability" to 3.0,
        "Damage" to 3.7, "Mobility" to 2.8, "Teamfight Impact" to 3.7,
        "Lane Strength" to 3.3, "Scaling" to 3.2, "Peel / Protection" to 2.8
    )

    private fun balanceScore(items: List<Hero>): Double {
        if (items.isEmpty()) return 50.0
        val error = balanceFields.map { field ->
            val average = items.sumOf { it.number(field) } / items.size
            abs((targets[field] ?: 0.0) - average)
        }.average()
        return (100.0 - error * 18.0).coerceIn(0.0, 100.0)
    }

    private fun compositionFit(teamNames: List<String>, candidate: Hero): Pair<Double, List<String>> {
        val current = teamNames.mapNotNull { heroes[it] }
        val before = if (current.isEmpty()) 50.0 else balanceScore(current)
        val after = balanceScore(current + candidate)
        val reasons = mutableListOf<String>()
        for (field in balanceFields) {
            val target = targets[field] ?: continue
            val now = current.sumOf { it.number(field) } / maxOf(1, current.size)
            val next = (current.sumOf { it.number(field) } + candidate.number(field)) / (current.size + 1)
            if (abs(target - now) > 0.7 && abs(target - next) < abs(target - now)) {
                reasons.add("improves the team's ${field.lowercase(Locale.US)} balance")
            }
        }
        return ((after - before) * 0.35).coerceIn(-15.0, 15.0) to reasons
    }

    private fun priority(hero: Hero): Double = when (hero.text("Draft Priority", "Low")) {
        "Very High" -> 100.0; "High" -> 80.0; "Medium" -> 60.0; "Low–Medium" -> 45.0; "Low" -> 35.0; else -> 35.0
    }
    private fun tier(hero: Hero): Double = when (hero.text("Tier", "B")) {
        "S" -> 100.0; "A" -> 82.0; "B" -> 65.0; "C" -> 48.0; "D" -> 32.0; else -> 50.0
    }

    private fun rankPicks(teamNames: List<String>, unavailable: Set<String>, limit: Int): List<Ranked> {
        val (baseCoverage, missing) = roleCoverage(teamNames)
        return heroes.values.filter { it.name !in unavailable }.map { hero ->
            val (metaScore, metaNote) = meta(hero)
            val coverageAfter = roleCoverage(teamNames + hero.name).first
            val roleGain = (coverageAfter - baseCoverage) * 12.0
            val (compGain, compReasons) = compositionFit(teamNames, hero)
            val score = 0.40 * metaScore + 0.20 * tier(hero) + 0.15 * priority(hero) +
                0.15 * minOf(100.0, roleGain * 7.0) + 0.10 * (50.0 + compGain)
            val reasons = mutableListOf(metaNote, "${hero.text("Tier") } tier; ${hero.text("Draft Priority")} draft priority")
            if (roleGain > 0) reasons.add("adds coverage for ${hero.roles.filter { it in missing }.joinToString()}")
            reasons.addAll(compReasons.take(2))
            Ranked(hero.name, score, reasons.take(4), hero.text("Primary Role", ""))
        }.sortedByDescending { it.score }.take(limit)
    }

    private fun rankBans(unavailable: Set<String>, opponentPicks: List<String>, limit: Int): List<Ranked> {
        val missing = roleCoverage(opponentPicks).second
        return heroes.values.filter { it.name !in unavailable }.map { hero ->
            val metaScore = meta(hero).first
            val fit = if (hero.roles.any { it in missing }) 8.0 else 0.0
            val score = 0.55 * metaScore + 0.25 * priority(hero) + 0.20 * tier(hero) + fit
            Ranked(hero.name, score, listOf("strong current workbook meta/priority signal", if (fit > 0) "could fit an unfilled enemy role" else "high general draft value"), hero.text("Primary Role", ""))
        }.sortedByDescending { it.score }.take(limit)
    }

    private fun inferOpponentDirection(enemyNames: List<String>): Pair<String, String> {
        if (enemyNames.isEmpty()) return "Not enough enemy picks to infer a composition direction." to "Confidence: low."
        val selected = enemyNames.mapNotNull { heroes[it] }
        fun avg(field: String) = selected.sumOf { it.number(field) } / selected.size
        val initiation = avg("Initiation")
        val cc = avg("Crowd Control")
        val scaling = avg("Scaling")
        val pick = avg("Pick Potential")
        val mobility = avg("Mobility")
        return when {
            initiation >= 4 && cc >= 3.5 -> "Possible early engage and fighting composition (Bloodrush hypothesis)." to "Observed Icons have strong initiation and crowd-control profiles; confidence low to medium."
            pick >= 4 && mobility >= 3.5 -> "Possible vision, ambush and pick composition (Black Hole hypothesis)." to "Observed Icons have pick potential and mobility; confidence low to medium."
            scaling >= 3.8 -> "Possible economy and late-scaling composition (Wall Street hypothesis)." to "Observed Icons have stronger scaling profiles; confidence low to medium."
            else -> "Enemy strategy direction is not yet clear." to "Current picks do not strongly indicate one doctrine; confidence low."
        }
    }

    private fun strategy(bluePicks: List<String>, redPicks: List<String>, side: String): String {
        validate(bluePicks, redPicks, emptyList())
        val names = if (side == "blue") bluePicks else redPicks
        require(names.size == 5) { "Strategy analysis needs all five of your picked Icons." }
        val selected = names.map { heroes.getValue(it) }
        fun avg(field: String) = selected.sumOf { it.number(field) } / selected.size
        val statsFields = listOf("Initiation", "Crowd Control", "Damage", "Durability", "Mobility", "Pick Potential", "Teamfight Impact", "Lane Strength", "Scaling", "Peel / Protection")
        val stats = statsFields.associateWith { avg(it) }
        val doctrine = when {
            avg("Initiation") >= 4 && avg("Crowd Control") >= 3.5 && avg("Lane Strength") >= 3 -> "Bloodrush" to "Your draft has the initiation and control profile to contest fights and pressure early."
            avg("Pick Potential") >= 3.8 && avg("Mobility") >= 3.2 -> "Black Hole" to "Your draft has tools to create picks and use map information to punish isolated opponents."
            else -> "Wall Street" to "Your draft appears better suited to measured objective and economy play than forcing constant fights."
        }
        val (coverage, missing) = roleCoverage(names)
        return buildString {
            append("LOCAL PRE-GAME STRATEGY · PATCH 5.1\n")
            append("Suggested doctrine: ${doctrine.first}\n${doctrine.second}\n")
            append("\nRole coverage: $coverage / 5\n")
            if (missing.isNotEmpty()) append("Roles without a distinct assignment: ${missing.joinToString()}\n")
            append("\nTeam profile averages (workbook scale):\n")
            stats.forEach { (field, value) -> append("$field: ${fmt(value)}\n") }
            append("\nThis doctrine is a provisional composition heuristic. It is not a match-win prediction and does not replace the eleven in-game tactics controls.")
        }
    }

    private fun fmt(value: Double) = String.format(Locale.US, "%.1f", value)

    companion object {
        private val ROLES = listOf("Frontline", "Wildlands", "Central", "Flank", "Guardian")
    }
}
