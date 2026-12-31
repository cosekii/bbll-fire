package com.xx.blbl.playback

import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.response.SuperChatUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules of the SuperChat cards: at most two, queue, expiry, withdrawal and dedup. */
class SuperChatTest {
    private fun sc(
        id: Long,
        price: Long = 30,
        name: String? = "name$id",
        text: String? = "message $id",
        start: Long = 0,
        end: Long = 0,
        time: Long = 60
    ) = SuperChatModel().apply {
        this.id = id
        this.price = price
        user_info = name?.let { SuperChatUser().apply { uname = it } }
        message = text
        start_time = start
        end_time = end
        this.time = time
    }

    @Test
    fun showsTwoAndQueuesTheRest() {
        val queue = SuperChatQueue()
        (1L..4L).forEach { queue.add(sc(it), 10_000) }
        assertEquals(listOf(1L, 2L), queue.showing.map { it.item.id })
        assertEquals(listOf(3L, 4L), queue.waiting.map { it.item.id })
    }

    @Test
    fun expiresByServerTimesAndPromotesSkipsExpiredQueueItems() {
        val queue = SuperChatQueue()
        // 1: end_time in Unix seconds; 2: start_time + time; 3: now + time.
        queue.add(sc(1, end = 20), 10_000)
        queue.add(sc(2, start = 12, time = 5), 10_000)
        queue.add(sc(3, time = 30), 10_000)
        queue.add(sc(4, end = 15), 10_000)
        queue.add(sc(5, end = 50), 10_000)
        assertEquals(listOf(40_000L), queue.waiting.filter { it.item.id == 3L }.map { it.endAtMs })
        assertEquals(listOf(1L, 2L), queue.tick(14_999).map { it.item.id })
        assertEquals("full cards do not pull from queue yet", 3, queue.waiting.size)
        assertEquals(listOf(1L, 2L), queue.tick(15_000).map { it.item.id })
        // At 17s card 2 ends; expired card 4 (15s) must not flash on screen before card 3.
        assertEquals(listOf(1L, 3L), queue.tick(17_000).map { it.item.id })
        assertEquals(listOf(5L), queue.waiting.map { it.item.id })
        assertEquals(listOf(3L, 5L), queue.tick(20_000).map { it.item.id })
        assertEquals(listOf(5L), queue.tick(40_000).map { it.item.id })
        assertTrue(queue.tick(50_000).isEmpty())
        assertTrue(queue.waiting.isEmpty())
    }

    @Test
    fun endTimeUsesExactSecondsForStartPlusTime() {
        val queue = SuperChatQueue()
        queue.add(sc(1, start = 100, time = 10), 1_000)
        assertEquals(listOf(110_000L), queue.tick(1_000).map { it.endAtMs })
    }

    @Test
    fun dropsNullZeroIdsSeenIdsAndExpiredHistory() {
        val nowMs = 1_700_000_000_000L
        val nowSec = nowMs / 1000
        val queue = SuperChatQueue()
        val history = listOf(
            null,
            sc(0),
            sc(-5),
            sc(10, end = nowSec - 10),
            sc(11, end = nowSec + 30),
            sc(11, end = nowSec + 50),
            sc(12, end = nowSec)
        )
        queue.addAll(history, nowMs)
        queue.addAll(null, nowMs)
        assertEquals(listOf(11L), queue.showing.map { it.item.id })
        assertEquals((nowSec + 30) * 1000, queue.showing.single().endAtMs)
    }

    @Test
    fun fallbackDurationThatIsZeroOrLessIsDropped() {
        val queue = SuperChatQueue()
        queue.add(sc(9, start = 100, time = 0), 10_000)
        queue.add(sc(13, start = 0, time = 0), 10_000)
        queue.add(sc(14, start = 0, time = -5), 10_000)
        assertTrue(queue.showing.isEmpty())
    }

    @Test
    fun duplicateLiveAndHistoryNeverShowsTwiceEvenAfterExpiry() {
        val queue = SuperChatQueue()
        queue.add(sc(42, time = 10), 1_000)
        queue.add(sc(42, time = 10), 1_000)
        assertEquals(1, queue.showing.size)
        assertTrue(queue.tick(11_000).isEmpty())
        queue.add(sc(42, time = 10), 12_000)
        assertTrue("same id after expiry is still the same message", queue.showing.isEmpty())
        queue.clear()
        queue.add(sc(42, time = 10), 12_000)
        assertEquals(1, queue.showing.size)
    }

    @Test
    fun withdrawalRemovesShowingOrWaitingAndKeepsItWithdrawn() {
        val queue = SuperChatQueue(maxWaiting = 2)
        (1L..5L).forEach { queue.add(sc(it), 1_000) }
        assertEquals(listOf(1L, 2L), queue.showing.map { it.item.id })
        assertEquals(listOf(3L, 4L), queue.waiting.map { it.item.id })

        queue.remove(emptyList(), 2_000)
        assertEquals(2, queue.showing.size)
        queue.remove(listOf(2L, 4L, 999L), 2_000)
        assertEquals(listOf(1L, 3L), queue.showing.map { it.item.id })
        assertTrue(queue.waiting.isEmpty())

        // Withdrawing from waiting leaves the other waiting card alone.
        queue.add(sc(6), 3_000)
        queue.add(sc(7), 3_000)
        queue.remove(listOf(6L), 3_000)
        assertEquals(listOf(7L), queue.waiting.map { it.item.id })

        queue.add(sc(2, time = 5), 3_000)
        assertEquals(
            "a withdrawn message stays withdrawn",
            listOf(1L, 3L),
            queue.showing.map { it.item.id }
        )
        queue.clear()
        assertTrue(queue.showing.isEmpty() && queue.waiting.isEmpty())
    }
}
