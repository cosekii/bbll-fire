package com.xx.blbl.playback

import android.os.Bundle
import android.view.View
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.ui.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Episode sleep timer and the user's repeat-one setting. */
class SleepTimerRepeatTest : PageTest() {
    private fun startRealView() {
        open(Bundle().apply { putSerializable("model", video()) }, useFakeView = false)
        state.onPlayInfo(playInfo())
        fake.ready()
    }

    @Test
    fun episodeTimerRestoresRepeatOneOnlyWhenTimerTurnedItOff() {
        start()
        fake.repeatMode = Player.REPEAT_MODE_ONE
        page.sleep.select(SleepTimer.EPISODE)
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)

        page.sleep.select(0)
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)

        page.sleep.select(SleepTimer.EPISODE)
        page.sleep.select(30)
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)

        page.sleep.select(SleepTimer.EPISODE)
        page.sleep.cancel()
        assertEquals(
            "cancel restores timer's repeat change too",
            Player.REPEAT_MODE_ONE,
            fake.repeatMode
        )

        fake.repeatMode = Player.REPEAT_MODE_OFF
        page.sleep.select(SleepTimer.EPISODE)
        page.sleep.select(0)
        assertEquals(
            "timer must not turn on repeat one user never had",
            Player.REPEAT_MODE_OFF,
            fake.repeatMode
        )
    }

    @Test
    fun userRepeatKeyDuringEpisodeTimerWinsAndIsNotOverwrittenLater() {
        startRealView()
        val root = checkNotNull(page.playerView).rootView
        val repeatButton = root.findViewById<View>(R.id.button_repeat)
        repeatButton.performClick()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        page.sleep.select(SleepTimer.EPISODE)
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)

        // User presses repeat mid-way: timer leaves it alone on tick, select and cancel.
        repeatButton.performClick()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        page.sleep.tick()
        assertEquals(
            "user repeat key wins over timer tick",
            Player.REPEAT_MODE_ONE,
            fake.repeatMode
        )
        page.sleep.select(15)
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)

        // Pressed and immediately switched to 0 or cancelled before the next tick.
        page.sleep.select(SleepTimer.EPISODE)
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)
        repeatButton.performClick()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        page.sleep.cancel()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)

        // User turns repeat-one on mid-way when it started OFF: also user's choice.
        page.sleep.select(SleepTimer.EPISODE)
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)
        repeatButton.performClick()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        page.sleep.tick()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        page.sleep.select(0)
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
    }
}
