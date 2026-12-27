package com.climbcoach.app

enum class Actor { US, THEM }
data class DraftAction(val actor: Actor, val icon: String)

/** Confirmed draft state; manual and high-confidence automatic observations use the same validator. */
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

    /** Record an OCR-confirmed action only when it is the next expected draft step. */
    fun recordObserved(actionNumber: Int, actor: Actor, actionType: String, icon: String): String? {
        if (actionNumber != log.size + 1) {
            return "Observed action $actionNumber, but the local draft expects ${log.size + 1}. Resync is required."
        }
        if (actionType != nextType) {
            return "Observed $actionType at action $actionNumber, but the rules expect $nextType. No action was recorded."
        }
        return record(actor, icon)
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
