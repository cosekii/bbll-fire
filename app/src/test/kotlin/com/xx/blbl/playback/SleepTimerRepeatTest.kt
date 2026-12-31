package com.xx.blbl.playback

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.media3.common.FlagSet
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.SleepTimerDialog
import com.xx.blbl.ui.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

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

    @Test
    fun episodeSleepTimerFromMorePanelUpdatesRepeatLabel() {
        startRealView()
        fake.repeatMode = Player.REPEAT_MODE_ONE
        repeatChanged()
        val playerView = checkNotNull(page.playerView)
        playerView.showController()
        idle(500)
        val repeatButton = playerView.findViewById<View>(R.id.button_repeat)
        val caption = playerView.findViewById<TextView>(R.id.tv_player_action_text)
        assertTrue(repeatButton.requestFocus())
        idle(300)
        assertEquals("取消循环", repeatButton.contentDescription.toString())
        assertEquals("取消循环", caption.text.toString())

        buttons.onButtonClick(2)
        idle()
        val more = ShadowDialog.getLatestDialog() as Dialog
        more.findViewById<View>(R.id.button_sleep_timer).performClick()
        idle()
        val choice = ShadowDialog.getLatestDialog() as SleepTimerDialog
        val box = checkNotNull(choice.findViewById<ViewGroup>(R.id.sleep_choices))
        val episode = (0 until box.childCount)
            .map { box.getChildAt(it) as TextView }
            .single { it.text.toString() == "播完这一集" }
        episode.performClick()
        idle()
        repeatChanged()
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)
        assertEquals("单集循环", repeatButton.contentDescription.toString())
        assertTrue(repeatButton.requestFocus())
        idle(100)
        assertEquals("单集循环", caption.text.toString())

        page.sleep.cancel()
        repeatChanged()
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        assertEquals("取消循环", repeatButton.contentDescription.toString())
        assertEquals("取消循环", caption.text.toString())
    }

    private fun repeatChanged() =
        fake.each { onEvents(fake.player, Player.Events(FlagSet.Builder().build())) }
}
