package com.xx.blbl.ui.view.exoplayer

import androidx.media3.common.C
import com.xx.blbl.model.live.LiveQualityModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TWO_HOURS = 7_200_000L

class PlayerUiLogicTest {
    @Test
    fun readsTheDanmakuSettings() {
        assertEquals(
            listOf<Long>(3800, 7000, 6000, 5000, 3800, 3200, 2600, 2200, 1800, 1200, 3800),
            (0..10).map(PlayerUiLogic::danmakuDuration)
        )
        assertEquals(
            listOf(
                .55f, .6f, .65f, .7f, .75f, .8f, .85f, .9f, .95f, 1f, 1.14f, 1.3f, 1.4f, 1.5f,
                1.6f, 1.7f, 1.8f, 2f, 2.1f, 2.2f, 2.3f, 2.4f, 2.5f, 2.6f, 2.7f, 2.8f, 1.14f
            ),
            (30..56).map(PlayerUiLogic::danmakuTextScale)
        )
        assertEquals(1.14f, PlayerUiLogic.danmakuTextScale(0))
        assertEquals(
            listOf(.125f, .16f, .25f, .5f, .75f, 1f),
            listOf(-1, 0, 1, 3, 7, 9).map(PlayerUiLogic::danmakuArea)
        )
    }

    /** A tap on a picture that is 1000 wide. */
    private fun tap(x: Int, state: Int = 3, position: Long = 1000, duration: Long = 10_000) =
        PlayerUiLogic.seekDirection(state, position, duration, 1000, x.toFloat())

    @Test
    fun tapsAtTheSidesSeek() {
        assertEquals(listOf(false, null, null, true), listOf(349, 350, 650, 651).map { tap(it) })
        assertEquals(false, tap(349, position = 501))
        assertNull("at the start", tap(349, position = 500))
        assertNull("nothing plays", tap(100, state = 1))
        assertNull("at the end", tap(900, state = 4, position = 10_000))
        assertEquals(false, tap(100, state = 4, position = 10_000))
        assertEquals(false, tap(100, duration = C.TIME_UNSET))
        assertNull("unknown length", tap(900, duration = C.TIME_UNSET))
    }

    @Test
    fun seeksInsideTheVideo() {
        val positions = listOf(-100L, 0L, 5000L, 20_000L)
        assertEquals(
            listOf(0L, 0L, 5000L, 10_000L),
            positions.map { PlayerUiLogic.clampSeek(it, 10_000) }
        )
        assertEquals(5000L, PlayerUiLogic.clampSeek(5000, C.TIME_UNSET))
    }

    @Test
    fun aHeldKeySpeedsUp() {
        assertEquals(
            listOf(10_000L, 18_000L, 48_000L),
            listOf(0, 10, 40).map { PlayerUiLogic.timeBarStep(it, TWO_HOURS, 10_000) }
        )
        assertEquals("a short video", 3000L, PlayerUiLogic.timeBarStep(0, 60_000, 10_000))
        assertEquals(10_000L, PlayerUiLogic.timeBarStep(40, 600_000, 10_000))
        assertEquals(1000L, PlayerUiLogic.timeBarStep(0, 0, 10_000))
        assertEquals(
            "one press skips all of it",
            10_000L,
            PlayerUiLogic.skipStep(0, 60_000, 10_000)
        )
        assertEquals(3000L, PlayerUiLogic.skipStep(1, 60_000, 10_000))
        assertEquals(48_000L, PlayerUiLogic.skipStep(40, TWO_HOURS, 10_000))
        assertEquals(10_000L, PlayerUiLogic.skipStep(40, C.TIME_UNSET, 10_000))
    }

    @Test
    fun findsTheNextLowerLiveQuality() {
        val room = listOf(10_000, 150, 250).map { LiveQualityModel().apply { qn = it } }
        assertEquals(250, PlayerUiLogic.lowerLiveQuality(room, 10_000)?.qn)
        assertEquals(150, PlayerUiLogic.lowerLiveQuality(room, 250)?.qn)
        assertNull(PlayerUiLogic.lowerLiveQuality(room, 150))
        assertNull(PlayerUiLogic.lowerLiveQuality(null, 10_000))
    }
}
