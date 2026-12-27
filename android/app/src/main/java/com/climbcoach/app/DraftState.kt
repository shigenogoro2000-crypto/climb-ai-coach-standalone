package com.climbcoach.app

enum class Actor { US, THEM }
data class DraftAction(val actor: Actor, val icon: String)

/** Manually confirmed draft. OCR never adds to it. */
class DraftState {
    private val log = mutableListOf<DraftAction>()
    val actions: List<DraftAction> get() = log
    val complete get() = log.size == 20
    val nextType get() = typeAt(log.size + 1)

    fun typeAt(i: Int) = if (i <= 6 || i in 13..16) "ban" else "pick"
    private fun segment(i: Int) = when { i <= 6 -> 1..6; i <= 12 -> 7..12; i <= 16 -> 13..16; else -> 17..20 }

    /** Returns null on success, otherwise why the entry was rejected. */
    fun record(actor: Actor, icon: String): String? {
        if (complete) return "Draft is already complete"
        if (log.any { it.icon == icon }) return "$icon is already used"
        val seg = segment(log.size + 1)
        val done = seg.count { it <= log.size && log[it - 1].actor == actor }
        if (done >= seg.count() / 2) return "That side has no $nextType left in this phase"
        log.add(DraftAction(actor, icon))
        return null
    }
    fun undo() { if (log.isNotEmpty()) log.removeAt(log.lastIndex) }
    fun clear() = log.clear()
    fun picks(actor: Actor) = log.filterIndexed { i, a -> typeAt(i + 1) == "pick" && a.actor == actor }.map { it.icon }
    fun bans() = log.filterIndexed { i, _ -> typeAt(i + 1) == "ban" }.map { it.icon }

    /** Advice pauses when the on-screen action counter disagrees with the record. */
    fun mismatch(screenAction: Int?): String? =
        if (screenAction == null || complete || screenAction == log.size + 1) null
        else "PAUSED: screen shows action $screenAction, record is at ${log.size + 1}. Add or undo entries."
}
