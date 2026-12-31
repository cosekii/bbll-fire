package com.xx.blbl.playback

import com.xx.blbl.network.response.SuperChatModel

/** The SuperChats on screen and waiting. [nowMs] is monotonic (SystemClock.elapsedRealtime). */
class SuperChatQueue(
    private val maxWaiting: Int = 10,
    private val seen: MutableSet<Long> = mutableSetOf()
) {
    data class Card(val item: SuperChatModel, val shownAtMs: Long)

    private val active = mutableListOf<Card>()
    private val pending = mutableListOf<Card>()
    val showing: List<Card> get() = active
    val waiting: List<Card> get() = pending

    fun add(item: SuperChatModel?, nowMs: Long) {
        if (item == null || item.id <= 0L || item.id in seen) return
        seen.add(item.id)
        val card = Card(item, nowMs)
        if (active.size < MAX_SHOWING) {
            active.add(card)
        } else if (maxWaiting > 0) {
            if (pending.size >= maxWaiting) pending.removeAt(0)
            pending.add(card)
        }
        promote(nowMs)
    }

    fun remove(ids: Collection<Long>, nowMs: Long) {
        if (ids.isEmpty()) return
        seen.addAll(ids)
        active.removeAll { it.item.id in ids }
        pending.removeAll { it.item.id in ids }
        promote(nowMs)
    }

    fun tick(nowMs: Long): List<Card> {
        promote(nowMs)
        return active.toList()
    }

    /** Clears cards only; [seen] survives so same-room reconnects do not replay seen ids. */
    fun clear() {
        active.clear()
        pending.clear()
    }

    private fun promote(nowMs: Long) {
        active.removeAll { nowMs - it.shownAtMs >= DURATION_MS }
        while (active.size < MAX_SHOWING && pending.isNotEmpty()) {
            active.add(pending.removeAt(0).copy(shownAtMs = nowMs))
        }
    }

    private companion object {
        const val MAX_SHOWING = 2
        const val DURATION_MS = 10_000L
    }
}
