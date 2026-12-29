package com.xx.blbl.playback

import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.media3.exoplayer.SeekParameters
import com.xx.blbl.R
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.platform.ContinueWatching
import com.xx.blbl.platform.PublicHttp
import com.xx.blbl.ui.settings.ExtraSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mockStatic

/** What the page does twice a second while a video plays. */
class PageTickTest : PageTest() {
    /** Plays on to [position] and looks once. */
    private fun at(position: Long) {
        fake.position = position
        idle(500)
    }

    private fun next() = find<View>(R.id.view_next)

    private fun nextTitle() = find<TextView>(R.id.text_next).text.toString()

    @Test
    fun movesTheThinProgressBar() {
        preferences.edit().putBoolean("showBottomProgressBar", true).commit()
        start()
        at(60_000)
        val bar = find<ProgressBar>(R.id.bottom_progress_bar)
        assertEquals(listOf(600_000, 60_000), listOf(bar.max, bar.progress))
        page.stopVideo()
        assertEquals(0, bar.progress)
    }

    @Test
    fun showsAHiddenProgressBarAgain() {
        preferences.edit().putBoolean("showBottomProgressBar", true).commit()
        open()
        page.showPlaybackRequestError("failed")
        val bar = find<View>(R.id.bottom_progress_bar)
        assertEquals(View.GONE, bar.visibility)
        org.mockito.Mockito.`when`(view.isControllerFullyVisible).thenReturn(true)
        state.onPlayInfo(playInfo())
        assertEquals(View.GONE, bar.visibility)
        org.mockito.Mockito.`when`(view.isControllerFullyVisible).thenReturn(false)
        state.onPlayInfo(playInfo())
        assertEquals(View.VISIBLE, bar.visibility)
    }

    @Test
    fun savesEveryFifteenSeconds() {
        mockStatic(ContinueWatching::class.java).use { saved ->
            start()
            val before = asked("playHeartbeat").size
            idle(14_000)
            assertEquals(before, asked("playHeartbeat").size)
            fake.position = 44_000
            idle(1200)
            assertEquals(0, asked("playHeartbeat").last()[3])
            assertEquals(before + 1, asked("playHeartbeat").size)
            saved.verify { ContinueWatching.save(state.video, 44_001, 600_000) }
        }
    }

    @Test
    fun loadsDanmakuAheadOfThePosition() {
        start()

        fun segments() = asked("getVideoCommentWbi").map { it[2] }
        at(358_000)
        assertEquals(listOf<Any?>(1), segments())
        at(359_000)
        at(359_500)
        assertEquals(listOf<Any?>(1, 2), segments())
        assertEquals(2, state.danmakuSegment)
        state.danmakuComplete = true
        at(719_000)
        assertEquals(listOf<Any?>(1, 2), segments())
    }

    @Test
    fun showsTheSubtitleOfTheMoment() {
        start()
        state.subtitleLines =
            json<List<SubtitleModel>>(
                """[{"content":"one","from":1,"to":2},{"content":"two","from":2,"to":3}]"""
            )
        val line = find<TextView>(R.id.text_subtitle)

        fun shown() = line.text.toString().takeIf { line.visibility == View.VISIBLE }
        val expected =
            mapOf(1000L to null, 1001L to "one", 2000L to "one", 2001L to "two", 3001L to null)
        for ((position, text) in expected) {
            at(position)
            assertEquals("$position", text, shown())
        }
    }

    @Test
    fun showsBothLanguagesOfTheMoment() {
        start()
        state.subtitleLines =
            json<List<SubtitleModel>>(
                """[{"content":"一","from":1,"to":3},{"content":"one","from":2,"to":4}]"""
            )
        val line = find<TextView>(R.id.text_subtitle)
        for ((position, text) in mapOf(2000L to "一", 2001L to "一\none", 3001L to "one")) {
            at(position)
            assertEquals("$position", text, "${line.text}")
        }
    }

    private fun clips(info: PlayInfoModel) = info.clips.orEmpty().map { it.clipType }

    @Test
    fun skipsTheOpeningAndTheEndOnce() {
        preferences.edit().putBoolean(ExtraSettings.SKIP, true).commit()
        val info = playInfo(
            more = ""","clip_info_list":[{"start":1,"end":2,"clipType":"OTHER"},
                {"start":10,"end":90,"clipType":"CLIP_TYPE_OP"},
                {"start":500,"end":590,"clipType":"CLIP_TYPE_ED"}]"""
        )
        start(info)
        at(20_000)
        assertEquals("a plain video has none", 20_000, fake.position)
        state.kind = MediaKind.SERIES
        at(1500)
        at(9_000)
        at(89_000)
        assertEquals("too late to help", 89_000, fake.position)
        val order = inOrder(player)
        at(20_000)
        assertEquals(90_000, fake.position)
        order.verify(player).setSeekParameters(SeekParameters.EXACT)
        order.verify(player).seekTo(90_000)
        order.verify(player).setSeekParameters(SeekParameters(2_500_000, 2_500_000))
        assertEquals("已跳过片头", lastToast())
        at(20_000)
        assertEquals("the viewer went back into it", 20_000, fake.position)
        at(500_000)
        assertEquals(590_000, fake.position)
        assertEquals("已跳过片尾", lastToast())
        assertEquals(listOf("OTHER"), clips(info))
    }

    @Test
    fun skipsNothingUnlessAsked() {
        preferences.edit().putBoolean(ExtraSettings.SKIP, false).commit()
        start(
            playInfo(
                more = ""","clip_info_list":[{"start":10,"end":90,"clipType":"CLIP_TYPE_OP"}]"""
            )
        )
        state.kind = MediaKind.SERIES
        at(20_000)
        assertEquals(20_000, fake.position)
    }

    @Test
    fun loadsTheHeatBarOncePerVideo() {
        preferences.edit().putBoolean(ExtraSettings.HEAT, true).commit()
        val pool = "https://api.bilibili.com/x/v1/dm/list.so?oid=11"
        // A static mock works on one thread only, and the page loads on its own.
        val threads = org.mockito.Mockito.mockConstruction(Thread::class.java) { thread, context ->
            org.mockito.Mockito.`when`(thread.start()).then {
                (context.arguments()[0] as Runnable).run()
            }
        }
        threads.use {
            mockStatic(PublicHttp::class.java).use { http ->
                http.`when`<String> { PublicHttp.get(pool) }.thenReturn("""<d p="1.5,1">a</d>""")
                start()
                assertEquals(listOf(null, 0L), calls(view, "setHeat").single())
                idle(1000)
                val (times, duration) = calls(view, "setHeat").last()
                assertEquals(listOf(1.5f), (times as FloatArray).toList())
                assertEquals(600_000L, duration)
                state.onPlayInfo(playInfo())
                idle(1000)
                assertEquals(2, calls(view, "setHeat").size)
                http.verify { PublicHttp.get(pool) }
            }
        }
    }

    @Test
    fun announcesTheNextPart() {
        start()
        state.settings.continuationMode = ContinuationPlayEnum.PlayEpisode.order
        state.parts = json("""[{"cid":11,"part":"first"},{"cid":12,"part":"second"}]""")
        at(588_000)
        assertEquals(View.GONE, next().visibility)
        at(588_001)
        assertEquals(View.VISIBLE, next().visibility)
        assertEquals("second", nextTitle())
        assertEquals(View.GONE, find<View>(R.id.imageView_next).visibility)
        assertTrue(state.nextPreviewed)
        assertEquals("its streams too", 12L, asked("getVideoPlayInfoWbi").last()[2])
        idle(5000)
        assertEquals(View.GONE, next().visibility)
        at(590_000)
        assertEquals("said once", View.GONE, next().visibility)
    }

    private fun announce(mode: ContinuationPlayEnum): String? {
        state.settings.continuationMode = mode.order
        state.nextPreviewed = false
        find<TextView>(R.id.text_next).text = ""
        at(595_000)
        return nextTitle().ifEmpty { null }
    }

    @Test
    fun announcesWhatTheSettingsPlayNext() {
        start()
        state.autoplay = true
        state.playlist = listOf(video(4))
        state.related = listOf(video(5, more = ""","pic":"https://i/5""""))
        assertEquals(null, announce(ContinuationPlayEnum.Disable))
        assertEquals("video 4", announce(ContinuationPlayEnum.CurrentList))
        assertEquals("video 5", announce(ContinuationPlayEnum.Recommend))
        assertEquals(View.VISIBLE, find<View>(R.id.imageView_next).visibility)
        assertEquals(null, announce(ContinuationPlayEnum.PlayEpisode))
        state.autoplay = false
        assertEquals(null, announce(ContinuationPlayEnum.Recommend))
        state.autoplay = true
        state.related = emptyList()
        assertEquals(null, announce(ContinuationPlayEnum.Recommend))
        state.collection = json(
            """{"sections":[{"episodes":[{"aid":1,"cid":11,"title":"a"},
            {"aid":3,"cid":33,"title":"b","arc":{"pic":""}}]}]}"""
        )
        assertEquals("b", announce(ContinuationPlayEnum.PlayEpisode))
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json(
            """[{"cid":11,"title":"1"},{"cid":12,"title":"2","long_title":"","show_title":"2"}]"""
        )
        assertEquals("2", announce(ContinuationPlayEnum.PlayEpisode))
        state.interactive = true
        assertEquals("a story ends with a choice", null, announce(ContinuationPlayEnum.PlayEpisode))
    }

    @Test
    fun tellsOtherScreensWhichEpisodePlayed() {
        start()
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json("""[{"cid":11,"title":"7"}]""")
        checkNotNull(state.video).epid = 70
        state.shownEpisode = 0
        fake.position = 9000
        page.saveProgress()
        assertEquals("playEpisode|70|9001|7", events.last())
        val told = events.size
        state.shownEpisode = 1
        page.saveProgress()
        assertEquals(told, events.size)
        assertEquals(2, asked("playHeartbeat").last()[3])
        state.kind = MediaKind.LIVE
        val sent = asked("playHeartbeat").size
        page.saveProgress()
        assertEquals("a live room has no progress", sent, asked("playHeartbeat").size)
    }
}
