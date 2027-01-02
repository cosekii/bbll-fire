package com.xx.blbl.ui.view.exoplayer

import android.graphics.Rect
import android.view.View
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveQualityModel
import com.xx.blbl.model.video.quality.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** The quality label on the live control bar matches the live quality the panel shows. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveQualitySummaryTest : PlayerViewTest() {
    private val qualities = listOf(
        LiveQualityModel().apply {
            qn = 10000
            desc = "原画"
        },
        LiveQualityModel().apply {
            qn = 400
            desc = "蓝光"
        },
        LiveQualityModel().apply {
            qn = 250
            desc = "超清"
        }
    )

    private fun enterLive(playingQn: Int) {
        // Same button setup as PlayerLoader.playLive.
        view.setShowHideOwnerInfo(false)
        view.showSettingButton(false)
        view.showHideEpisodeButton(false)
        view.showHideActionButton(false)
        view.showHideSubtitleButton(false)
        view.showHideFfRe(false)
        view.showHideNextPrevious(false)
        view.showHideRelatedButton(false)
        view.showHideRepeatButton(false)
        view.showHideLiveSettingButton(true)
        settings.setLiveQualities(qualities, playingQn)
        view.showController()
        idle(400)
    }

    @Test
    fun liveSummaryShowsCurrentLiveQualityNotEmptyOrLeftoverVideoQuality() {
        play()
        view.selectQuality(VideoQuality.Q1080P)
        view.showController()
        idle(400)
        assertTrue(textOf(R.id.tv_player_summary).contains(VideoQuality.Q1080P.showName))

        enterLive(10000)
        assertEquals("原画", textOf(R.id.tv_player_summary))

        // Without a previous video in the player, the live quality still shows.
        view.hideController()
        idle(400)
        view.selectQuality(null)
        enterLive(10000)
        assertEquals("原画", textOf(R.id.tv_player_summary))
    }

    @Test
    fun liveSummaryFollowsQualitySwitchAndFallbackAndClearsWithoutQualities() {
        play()
        enterLive(10000)
        assertEquals("原画", textOf(R.id.tv_player_summary))

        settings.setLiveQualities(qualities, 400)
        assertEquals("蓝光", textOf(R.id.tv_player_summary))

        // The room gave a lower quality than asked for; the panel and bar agree on it.
        settings.setLiveQualities(listOf(qualities[1], qualities[2]), 250)
        assertEquals("超清", textOf(R.id.tv_player_summary))

        settings.setLiveQualities(null, 0)
        assertEquals("", textOf(R.id.tv_player_summary))
    }

    @Test
    fun liveQualitySummaryNeverOverlapsFocusedButtonCaptionAndStaysAtRightMargin() {
        play()
        enterLive(10000)
        val summary = find<View>(R.id.tv_player_summary)
        val caption = find<View>(R.id.tv_player_action_text)
        for (id in listOf(R.id.button_play, R.id.button_dm_switch, R.id.button_live_settings)) {
            view.showController()
            idle(100)
            assertTrue(find<View>(id).requestFocus())
            idle(200)
            val summaryRect = Rect().also(summary::getGlobalVisibleRect)
            val captionRect = Rect().also(caption::getGlobalVisibleRect)
            assertFalse(
                "caption $captionRect overlaps summary $summaryRect on $id",
                Rect.intersects(captionRect, summaryRect)
            )
            val rightMargin = 1920 - summaryRect.right
            assertTrue("summary right margin $rightMargin in 80..96", rightMargin in 80..96)
            assertTrue(summary.isShown)
        }

        // Back to video playback: the bar shows the video quality and speed again.
        view.showHideLiveSettingButton(false)
        view.selectQuality(VideoQuality.Q1080P)
        view.showController()
        idle(400)
        assertEquals("${VideoQuality.Q1080P.showName} · 1.0×", textOf(R.id.tv_player_summary))
    }
}
