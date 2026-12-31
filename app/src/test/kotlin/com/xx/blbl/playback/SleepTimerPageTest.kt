package com.xx.blbl.playback

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.media3.common.Player
import com.xx.blbl.R
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.dialog.SleepTimerDialog
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/** Sleep timer on the real playback page with a replaceable monotonic clock. */
class SleepTimerPageTest : PageTest() {
    private var now = 1_000_000L

    private fun fakeClock() {
        now = 1_000_000L
        page.sleep.clock = { now }
    }

    private fun startRealView() {
        open(Bundle().apply { putSerializable("model", video()) }, useFakeView = false)
        state.onPlayInfo(playInfo())
        fake.ready()
    }

    private fun multiPart() {
        start()
        state.autoplay = true
        state.settings.continuationMode = ContinuationPlayEnum.PlayEpisode.order
        state.parts = json(
            """[{"cid":11,"part":"first"},{"cid":12,"part":"second"},{"cid":13,"part":"third"}]"""
        )
    }

    private fun choiceItems(dialog: android.app.Dialog): ViewGroup =
        dialog.findViewById(R.id.sleep_choices)

    @Test
    fun optionsAndLabelsMatchSpecForVideoAndLive() {
        start()
        assertEquals(listOf(0, 15, 30, 60, 90, -1), page.sleep.options(false))
        assertEquals(listOf(0, 15, 30, 60, 90), page.sleep.options(true))
        assertEquals(0, page.sleep.minutes)
        assertEquals("", page.sleep.status)
        page.sleep.tick()
        assertEquals("", page.sleep.status)
        assertEquals("关闭", page.sleep.label(0))
        assertEquals("15 分钟", page.sleep.label(15))
        assertEquals("30 分钟", page.sleep.label(30))
        assertEquals("60 分钟", page.sleep.label(60))
        assertEquals("90 分钟", page.sleep.label(90))
        assertEquals("播完这一集", page.sleep.label(SleepTimer.EPISODE))
    }

    @Test
    fun statusShowsRemainingMinutesRoundingUpAndEmptyWhenOff() {
        start()
        fakeClock()
        page.sleep.select(30)
        assertEquals(30, page.sleep.minutes)
        assertEquals("剩 30 分钟", page.sleep.status)
        now += 2 * 60_000L + 1
        page.sleep.tick()
        assertEquals("剩 28 分钟", page.sleep.status)
        now = 1_000_000L + 30 * 60_000L - 1
        assertEquals("剩 1 分钟", page.sleep.status)
        page.sleep.select(0)
        assertEquals(0, page.sleep.minutes)
        assertEquals("", page.sleep.status)
    }

    @Test
    fun defaultMonotonicClockWorksWithoutReplacingIt() {
        start()
        page.sleep.select(15)
        assertEquals(15, page.sleep.minutes)
        assertEquals("剩 15 分钟", page.sleep.status)
        page.sleep.cancel()
        assertEquals(0, page.sleep.minutes)
        assertEquals("", page.sleep.status)
    }

    @Test
    fun warningFiresOnceAtOneMinuteAndPlaybackActionsDoNotCancelOrReset() {
        start()
        fakeClock()
        page.sleep.select(15)
        val deadline = now + 15 * 60_000L

        now = deadline - 61_000L
        ShadowToast.reset()
        page.sleep.tick()
        assertNull(lastToast())
        assertEquals("剩 2 分钟", page.sleep.status)

        now = deadline - 60_000L
        page.sleep.tick()
        assertEquals("定时关闭：1 分钟后停止播放", lastToast())
        ShadowToast.reset()

        page.player?.pause()
        page.player?.play()
        page.player?.seekTo(30_000L)
        buttons.onPlaySpeedChange(1.25f)
        page.retry()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(15, page.sleep.minutes)
        assertEquals("剩 1 分钟", page.sleep.status)

        now = deadline - 30_000L
        idle(2_000)
        assertNull("warning must only appear once", lastToast())
        assertTrue(page.isOpen)

        now = deadline
        idle(1_500)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
        assertFalse(fake.playWhenReady)
    }

    @Test
    fun expiryPausesSavesProgressClearsKeepScreenOnAndLeavesWithRealView() {
        startRealView()
        val realView = checkNotNull(page.playerView)
        assertTrue(realView.keepScreenOn)
        fakeClock()
        fake.position = 123_456L
        page.sleep.select(15)
        now += 15 * 60_000L
        idle(1_200)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
        assertFalse(fake.playWhenReady)
        assertFalse(realView.keepScreenOn)
        assertEquals("playUgc|1|11|123457", events.last())
        assertNull(page.player)
    }

    @Test
    fun expiryClosesMoreAndChoiceDialogsWithoutResumingPlayback() {
        start()
        assertTrue(fake.playWhenReady)
        fakeClock()
        buttons.onButtonClick(2)
        val more = ShadowDialog.getLatestDialog()
        assertTrue(more is VideoActionsDialog)
        more?.findViewById<View>(R.id.button_sleep_timer)?.performClick()
        idle()
        val choice = ShadowDialog.getLatestDialog()
        assertTrue("choice dialog should open from more panel", choice is SleepTimerDialog)
        assertFalse(fake.playWhenReady)

        page.sleep.select(15)
        now += 15 * 60_000L
        page.sleep.tick()
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
        assertFalse("dismissing dialogs must not resume playback", fake.playWhenReady)
        assertEquals(false, choice?.isShowing)
        assertEquals(false, more?.isShowing)
        assertNull(page.player)
    }

    @Test
    fun morePanelShowsRemainingMinutesAndChoiceDialogRestoresFocus() {
        start()
        fakeClock()
        buttons.onButtonClick(2)
        val more = ShadowDialog.getLatestDialog()
        assertTrue(more is VideoActionsDialog)
        val row = checkNotNull(more?.findViewById<View>(R.id.button_sleep_timer))
        row.performClick()
        idle()
        val choice = ShadowDialog.getLatestDialog() as? SleepTimerDialog
        assertTrue(choice?.isShowing == true)
        assertEquals(6, choiceItems(checkNotNull(choice)).childCount)

        choiceItems(checkNotNull(choice)).getChildAt(2).performClick()
        idle()
        assertEquals(false, choice?.isShowing)
        assertEquals(30, page.sleep.minutes)
        assertEquals(
            "剩 30 分钟",
            more?.findViewById<android.widget.TextView>(
                R.id.text_sleep_value
            )?.text.toString()
        )
        assertTrue(row.hasFocus() || more?.currentFocus === row)

        row.performClick()
        idle()
        val reopened = ShadowDialog.getLatestDialog()
        reopened.dismiss()
        idle()
        assertTrue(row.hasFocus() || more?.currentFocus === row)
        more?.dismiss()
        idle()
        assertTrue("closing more panel resumes playback", fake.playWhenReady)
        page.sleep.cancel()
    }

    @Test
    fun switchingEpisodeQualityAndStreamReloadKeepOriginalDeadline() {
        start()
        fakeClock()
        state.parts = json("""[{"cid":11,"part":"first"},{"cid":12,"part":"second"}]""")
        page.sleep.select(60)
        now += 10 * 60_000L
        page.sleep.tick()
        assertEquals("剩 50 分钟", page.sleep.status)

        buttons.onNext()
        state.onPlayInfo(playInfo())
        fake.ready()
        assertEquals(12L, state.video?.cid)
        assertEquals(60, page.sleep.minutes)
        assertEquals("剩 50 分钟", page.sleep.status)

        state.loadCurrentMedia()
        state.onPlayInfo(playInfo(quality = 64))
        fake.ready()
        assertEquals("剩 50 分钟", page.sleep.status)
        assertTrue(fake.playWhenReady)

        now = 1_000_000L + 60 * 60_000L
        page.sleep.tick()
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
    }

    @Test
    fun hidingOrBackgroundingPageDoesNotCancelTimer() {
        start()
        fakeClock()
        page.sleep.select(15)
        hide(true)
        assertNull(page.player)
        page.sleep.tick()
        assertEquals(15, page.sleep.minutes)

        page.sleep.select(SleepTimer.EPISODE)
        page.sleep.tick()
        assertEquals(SleepTimer.EPISODE, page.sleep.minutes)
        assertEquals("播完这一集", page.sleep.status)

        hide(false)
        page.sleep.select(15)
        home()
        page.sleep.tick()
        assertEquals(15, page.sleep.minutes)
        comeBack()
        assertEquals(15, page.sleep.minutes)
        page.sleep.cancel()
    }

    @Test
    fun leavingPlaybackPageCancelsTimerAndStopsCallbacks() {
        start()
        fakeClock()
        page.sleep.select(15)
        now += 2 * 60_000L
        assertEquals("剩 13 分钟", page.sleep.status)
        page.leave()
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
        assertEquals(0, page.sleep.minutes)
        assertEquals("", page.sleep.status)
        ShadowToast.reset()
        now += 20 * 60_000L
        idle(5_000)
        page.sleep.tick()
        assertNull(lastToast())
        assertEquals(0, page.sleep.minutes)
    }

    @Test
    fun afterEpisodeBlocksRepeatOnePreviewAndAutoNextAndLeavesAtEnd() {
        multiPart()
        fake.repeatMode = Player.REPEAT_MODE_ONE
        page.sleep.select(SleepTimer.EPISODE)
        assertEquals(SleepTimer.EPISODE, page.sleep.minutes)
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)
        assertEquals("播完这一集", page.sleep.status)

        fake.repeatMode = Player.REPEAT_MODE_ONE
        page.sleep.tick()
        assertEquals(
            "user turning repeat-one back on mid-way wins over the timer",
            Player.REPEAT_MODE_ONE,
            fake.repeatMode
        )

        state.nextPreviewed = false
        fake.position = 588_001L
        page.sleep.tick()
        idle(600)
        assertEquals(View.GONE, find<View>(R.id.view_next).visibility)
        assertTrue(state.nextPreviewed)

        fake.position = 600_000L
        fake.end()
        assertEquals("must not advance to the next part", 11L, state.video?.cid)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
        assertFalse(fake.playWhenReady)
        assertEquals(0, page.sleep.minutes)
    }

    @Test
    fun afterEpisodeBlocksCollectionAutoPlay() {
        start()
        state.autoplay = true
        state.settings.continuationMode = ContinuationPlayEnum.PlayEpisode.order
        state.collection = json(
            """{"sections":[{"episodes":[{"aid":1,"cid":11,"title":"a"},
            {"aid":3,"cid":33,"title":"b","arc":{"pic":""}}]}]}"""
        )
        page.sleep.select(SleepTimer.EPISODE)
        fake.position = 600_000L
        fake.end()
        assertEquals(1L, state.video?.aid)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
    }

    @Test
    fun afterEpisodeBlocksSeriesAutoPlay() {
        start()
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json(
            """[{"cid":11,"title":"1"},{"cid":12,"title":"2","long_title":"","show_title":"2"}]"""
        )
        state.video?.epid = 70
        state.shownEpisode = 0
        page.sleep.select(SleepTimer.EPISODE)
        fake.position = 600_000L
        fake.end()
        assertEquals(11L, state.video?.cid)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
    }

    @Test
    fun afterEpisodeStillAllowsManualNextAndStaysArmed() {
        multiPart()
        page.sleep.select(SleepTimer.EPISODE)
        state.playNext(true)
        assertEquals(12L, state.video?.cid)
        assertEquals(SleepTimer.EPISODE, page.sleep.minutes)
        assertFalse(page.exiting)
    }

    @Test
    fun switchingAwayFromAfterEpisodeRestoresNextPreview() {
        multiPart()
        page.sleep.select(SleepTimer.EPISODE)
        assertTrue(state.nextPreviewed)
        page.sleep.select(30)
        assertFalse(state.nextPreviewed)

        page.sleep.select(SleepTimer.EPISODE)
        assertTrue(state.nextPreviewed)
        page.sleep.select(0)
        assertFalse(state.nextPreviewed)
        assertEquals(0, page.sleep.minutes)
    }

    @Test
    fun timedTimerAllowsAutoNextAndKeepsCounting() {
        multiPart()
        fakeClock()
        page.sleep.select(30)
        now += 5 * 60_000L
        assertFalse(page.sleep.onEnded())
        fake.position = 600_000L
        fake.end()
        assertEquals(12L, state.video?.cid)
        assertFalse(page.exiting)
        assertTrue(page.isOpen)
        assertEquals(30, page.sleep.minutes)
        assertEquals("剩 25 分钟", page.sleep.status)
        assertFalse(page.sleep.onEnded())
    }

    @Test
    fun liveTimerWarnsAndExpiresLikeVideo() {
        startLive()
        fake.ready()
        fakeClock()
        page.sleep.select(15)
        assertTrue(fake.playWhenReady)
        now += 14 * 60_000L
        page.sleep.tick()
        assertEquals("定时关闭：1 分钟后停止播放", lastToast())
        now += 60_000L
        page.sleep.tick()
        assertFalse(fake.playWhenReady)
        assertTrue(page.exiting)
        assertFalse(page.isOpen)
    }

    @Test
    fun expiryAfterHomeReleasesPlayerStillCancelsTimer() {
        start()
        fakeClock()
        page.sleep.select(15)
        home()
        assertNull(page.player)
        now += 15 * 60_000L
        page.sleep.tick()
        assertEquals(0, page.sleep.minutes)
        assertEquals("", page.sleep.status)
    }

    @Test
    fun liveSettingsRowOpensLiveChoicesWithoutEpisodeOption() {
        open(
            Bundle().apply {
                putSerializable(
                    "model",
                    json<VideoModel>(
                        "{\"aid\":6,\"title\":\"room\",\"redirect_url\":\"https://live.bilibili.com/6\"}"
                    )
                )
            },
            useFakeView = false
        )
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        fake.ready()
        val playerView = checkNotNull(page.playerView)
        val liveSettings = playerView.settings()
        assertTrue(liveSettings.onSleepTimer != null)

        checkNotNull(liveSettings.onSleepTimer).invoke()
        idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog is SleepTimerDialog)
        val box = choiceItems(checkNotNull(dialog))
        assertEquals(5, box.childCount)
        assertEquals("15 分钟", (box.getChildAt(1) as android.widget.TextView).text.toString())

        box.getChildAt(1).performClick()
        idle()
        assertEquals(15, page.sleep.minutes)
        assertFalse(dialog.isShowing)
        page.sleep.cancel()
    }

    @Test
    fun tickOnDetachedPageCancelsItself() {
        val timer = SleepTimer(PlaybackFragment()) { now }
        ShadowDialog.reset()
        timer.showChoices(live = false)
        assertNull(ShadowDialog.getLatestDialog())
        timer.select(15)
        assertEquals(15, timer.minutes)
        timer.tick()
        assertEquals(0, timer.minutes)
        assertEquals("", timer.status)
    }
}
