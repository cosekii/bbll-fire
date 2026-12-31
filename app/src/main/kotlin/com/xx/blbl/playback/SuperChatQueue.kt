package com.xx.blbl.playback

import com.xx.blbl.network.response.SuperChatModel

/** The SuperChats on screen and the ones waiting for a place. Times in [nowMs] are Unix millis. */
class SuperChatQueue(private val maxWaiting: Int = 50) {
    data class Card(val item: SuperChatModel, val endAtMs: Long)

    private val active = mutableListOf<Card>()
    private val pending = mutableListOf<Card>()
    private val seen = mutableSetOf<Long>()
    val showing: List<Card> get() = active
    val waiting: List<Card> get() = pending

    fun add(item: SuperChatModel?, nowMs: Long, nowEpochMs: Long = nowMs) {
        if (item == null || item.id <= 0L || item.id in seen) return
        val endAtMs = endAt(item, nowMs, nowEpochMs)
        if (endAtMs <= nowMs) return
        seen.add(item.id)
        val card = Card(item, endAtMs)
        if (active.size <
            MAX_SHOWING
        ) {
            active.add(card)
        } else if (pending.size < maxWaiting) {
            pending.add(card)
        }
        promote(nowMs)
    }

    fun addAll(items: List<SuperChatModel?>?, nowMs: Long, nowEpochMs: Long = nowMs) {
        items.orEmpty().forEach { add(it, nowMs, nowEpochMs) }
    }

    fun remove(ids: Collection<Long>, nowMs: Long) {
        if (ids.isEmpty()) return
        active.removeAll { it.item.id in ids }
        pending.removeAll { it.item.id in ids }
        promote(nowMs)
    }

    fun tick(nowMs: Long): List<Card> {
        promote(nowMs)
        return active.toList()
    }

    fun clear() {
        active.clear()
        pending.clear()
        seen.clear()
    }

    private fun promote(nowMs: Long) {
        active.removeAll { it.endAtMs <= nowMs }
        pending.removeAll { it.endAtMs <= nowMs }
        while (active.size < MAX_SHOWING && pending.isNotEmpty()) {
            active.add(pending.removeAt(0))
        }
    }

    /** Converts server Unix-second times onto the [nowMs] time base using wall clock [nowEpochMs]. */
    private fun endAt(item: SuperChatModel, nowMs: Long, nowEpochMs: Long) = when {
        item.end_time > 0 -> nowMs - nowEpochMs + item.end_time * 1000

        item.start_time > 0 && item.time > 0 ->
            nowMs - nowEpochMs +
                (item.start_time + item.time) * 1000

        else -> nowMs + item.time * 1000
    }

    private companion object {
        const val MAX_SHOWING = 2
    }
}
