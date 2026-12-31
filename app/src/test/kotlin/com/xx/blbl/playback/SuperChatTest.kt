package com.xx.blbl.playback

import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.response.SuperChatUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules of SuperChat cards: two on screen, 10s each, 10 waiting, withdrawal and seen ids. */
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

    private fun ids(cards: List<SuperChatQueue.Card>) = cards.map { it.item.id }

    @Test
    fun showsTwoAndQueuesTheRest() {
        val queue = SuperChatQueue()
        (1L..4L).forEach { queue.add(sc(it), 10_000) }
        assertEquals(listOf(1L, 2L), ids(queue.showing))
        assertEquals(listOf(3L, 4L), ids(queue.waiting))
    }

    @Test
    fun eachCardShowsTenSecondsFromPromotionNotArrival() {
        val queue = SuperChatQueue()
        queue.add(sc(1, end = 999_999), 1_000)
        queue.add(sc(2, time = 1), 1_000)
        queue.add(sc(3), 5_000)
        assertEquals(listOf(1L, 2L), ids(queue.showing))
        assertEquals(listOf(3L), ids(queue.waiting))

        assertEquals(listOf(1L, 2L), ids(queue.tick(10_999)))
        assertEquals("queued time does not count", listOf(3L), ids(queue.tick(11_000)))
        assertEquals("10s counted from promotion", listOf(3L), ids(queue.tick(20_999)))
        assertTrue(queue.tick(21_000).isEmpty())
        assertTrue(queue.waiting.isEmpty())
    }

    @Test
    fun serverTimesNeverDropOrExpireCards() {
        val queue = SuperChatQueue()
        queue.add(sc(1, start = 100, end = 110, time = 1), 1_000_000)
        queue.add(sc(2, start = 0, time = 0), 1_000_000)
        queue.add(sc(3, start = 100, end = 101, time = -5), 1_000_000)
        assertEquals(listOf(1L, 2L), ids(queue.showing))
        assertEquals(listOf(3L), ids(queue.waiting))
        assertEquals(listOf(1L, 2L), ids(queue.tick(1_009_999)))
        assertEquals(listOf(3L), ids(queue.tick(1_010_000)))
        assertEquals(listOf(3L), ids(queue.tick(1_019_999)))
        assertTrue(queue.tick(1_020_000).isEmpty())
    }

    @Test
    fun dropsNullAndNonPositiveIdsAndDeduplicates() {
        val queue = SuperChatQueue()
        val items = listOf(null, sc(0), sc(-5), sc(10, end = 1), sc(10, end = 2))
        items.forEach { queue.add(it, 50_000) }
        queue.add(null, 50_000)
        assertEquals(listOf(10L), ids(queue.showing))
        assertTrue(queue.waiting.isEmpty())
    }

    @Test
    fun seenIdsSurviveClearAndExpiryForReconnect() {
        val queue = SuperChatQueue()
        queue.add(sc(42), 1_000)
        assertEquals(1, queue.showing.size)
        assertTrue(queue.tick(11_000).isEmpty())
        queue.add(sc(42), 12_000)
        assertTrue("same id after expiry is still the same message", queue.showing.isEmpty())
        queue.clear()
        queue.add(sc(42), 12_500)
        assertTrue("clearing cards on reconnect keeps seen ids", queue.showing.isEmpty())
    }

    @Test
    fun withdrawalBlocksIdsWithdrawnBeforeTheyArrive() {
        val queue = SuperChatQueue()
        (1L..5L).forEach { queue.add(sc(it), 1_000) }
        assertEquals(listOf(1L, 2L), ids(queue.showing))
        assertEquals(listOf(3L, 4L, 5L), ids(queue.waiting))

        queue.remove(emptyList(), 2_000)
        assertEquals(2, queue.showing.size)
        queue.remove(listOf(2L, 4L, 999L), 2_000)
        assertEquals(listOf(1L, 3L), ids(queue.showing))
        assertEquals(listOf(5L), ids(queue.waiting))

        queue.add(sc(6), 3_000)
        queue.remove(listOf(5L), 3_000)
        assertEquals(listOf(6L), ids(queue.waiting))

        // Delete arrives before the message itself; late history or live must not show it.
        queue.remove(listOf(8L), 3_500)
        queue.add(sc(8), 3_600)
        assertEquals(listOf(1L, 3L), ids(queue.showing))
        assertEquals(listOf(6L), ids(queue.waiting))

        queue.add(sc(2, time = 5), 3_700)
        assertEquals(listOf(1L, 3L), ids(queue.showing))
        queue.clear()
        assertTrue(queue.showing.isEmpty() && queue.waiting.isEmpty())
    }

    @Test
    fun waitingQueueDefaultsToTenAndDropsOldestWhenFull() {
        val queue = SuperChatQueue()
        (1L..14L).forEach { queue.add(sc(it), 1_000) }
        assertEquals(listOf(1L, 2L), ids(queue.showing))
        assertEquals((5L..14L).toList(), ids(queue.waiting))
        assertEquals(listOf(5L, 6L), ids(queue.tick(11_000)))

        val two = SuperChatQueue(maxWaiting = 2)
        (1L..5L).forEach { two.add(sc(it), 1_000) }
        assertEquals(listOf(4L, 5L), ids(two.waiting))
    }

    @Test
    fun zeroWaitingLimitKeepsOnlyTheTwoOnScreen() {
        val queue = SuperChatQueue(maxWaiting = 0)
        (1L..4L).forEach { queue.add(sc(it), 1_000) }
        assertEquals(listOf(1L, 2L), ids(queue.showing))
        assertTrue(queue.waiting.isEmpty())
    }
}
