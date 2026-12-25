package com.xx.blbl.playback

import android.view.View
import androidx.media3.exoplayer.ExoPlayer
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.model.player.WatchingTotalNumberModel
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.PlayerInfoDataWrapper
import com.xx.blbl.network.response.SubtitleResponse
import com.xx.blbl.ui.adapter.RelatedVideosAdapter
import com.xx.blbl.ui.view.interaction.InteractionVideoHandleView
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

/** What arrives after the stream: details, subtitles, viewers and the choices of a story. */
class DetailsTest : PlaybackTest() {
    private fun start(video: VideoModel = video()) {
        state.video = video
        state.onPlayInfo(playInfo())
    }

    private fun details(data: String): BaseResponse<VideoDetailModel> =
        json("""{"code":0,"data":$data}""")

    private fun playerInfo(data: String, code: Int = 0): BaseResponse<PlayerInfoDataWrapper> =
        json("""{"code":$code,"data":$data}""")

    private val twoLanguages =
        """{"subtitle":{"subtitles":[{"lan":"zh","subtitle_url":"https://s/zh"},
        {"lan":"en","subtitle_url":"https://s/en"}]}}"""

    @Test
    fun showsRelatedVideos() {
        start()
        val adapter = RelatedVideosAdapter()
        page.relatedAdapter = adapter
        answer("getVideoDetail", details("""{"Related":[{"aid":7}]}"""))
        assertEquals(1, state.related?.size)
        assertEquals(1, adapter.itemCount)
        assertEquals(listOf(true, true, false), shown("showRelatedButton").map { it.single() })
        page.relatedAdapter = null
        answer("getVideoDetail", details("""{"Related":[{"aid":7},{"aid":8}],"View":{}}"""))
        assertEquals(2, state.related?.size)
        assertEquals(true, shown("showRelatedButton").last().single())
    }

    @Test
    fun hidesRelatedVideosWithoutAny() {
        start()
        answer("getVideoDetail", details("""{"Related":[]}"""))
        answer("getVideoDetail", null)
        fail("getVideoDetail", IOException())
        assertEquals(
            listOf(true, false, false, false, false),
            shown("showRelatedButton").map { it.single() }
        )
    }

    @Test
    fun fillsInWhatTheListDidNotKnow() {
        start(json("""{"aid":1,"cid":11}"""))
        val view = """{"title":"title","pic":"pic","desc":"desc","pubdate":5,"stat":{},
            "owner":{"mid":"3"},"pages":[{"cid":11}],"ugc_season":{"sections":[{"id":1}]}}"""
        answer("getVideoDetail", details("""{"View":$view}"""))
        val video = playing
        assertEquals(
            listOf<Any?>("title", "pic", "desc", 5L),
            listOf<Any?>(video.title, video.pic, video.desc, video.pubdate)
        )
        assertEquals(1, state.videoParts().size)
        assertEquals(1, state.collection?.sections?.size)
        verify(page).updateEpisodeHeader()
        verify(playerView).setShowHideOwnerInfo(true)
    }

    @Test
    fun keepsWhatTheListKnew() {
        start(video(more = ""","pic":"own""""))
        state.parts = json("""[{"cid":1},{"cid":2}]""")
        val view = """{"title":"other","pic":"other","pages":[],"ugc_season":{"sections":[]}}"""
        answer("getVideoDetail", details("""{"View":$view}"""))
        assertEquals(listOf("video 1", "own"), listOf(playing.title, playing.pic))
        assertEquals(2, state.videoParts().size)
        assertNull(state.collection)
        verify(playerView).setShowHideOwnerInfo(false)
        page.playerView = null
        answer("getVideoDetail", details("""{"View":{"owner":{}}}"""))
        assertEquals("other", playing.title?.replace("video 1", "other"))
    }

    @Test
    fun ignoresDetailsOfAnotherVideo() {
        start()
        state.video = video(2, 22)
        val before = shown("showRelatedButton").size
        answer("getVideoDetail", details("""{"Related":[{"aid":7}]}"""))
        fail("getVideoDetail", IOException())
        answer("getPlayerInfoWbi", playerInfo(twoLanguages))
        answer("getWatchingNumber", json<BaseResponse<Any>>("""{"data":{"total":"9"}}"""))
        assertNull(state.related)
        assertNull(state.subtitles)
        assertEquals("", state.watching)
        assertEquals(before, shown("showRelatedButton").size)
    }

    @Test
    fun ignoresDetailsAfterThePageIsGone() {
        start()
        val before = shown("showRelatedButton").size
        `when`(page.isOpen).thenReturn(false)
        answer("getVideoDetail", null)
        fail("getVideoDetail", IOException())
        state.fragmentReference.clear()
        answer("getVideoDetail", null)
        fail("getVideoDetail", IOException())
        assertEquals(before, shown("showRelatedButton").size)
    }

    @Test
    fun showsTheNumberOfViewers() {
        start()
        val viewers = json<BaseResponse<WatchingTotalNumberModel>>("""{"data":{"total":"9万"}}""")
        answer("getWatchingNumber", viewers)
        answer("getWatchingNumber", null)
        answer("getWatchingNumber", json<BaseResponse<Any>>("{}"))
        fail("getWatchingNumber", IOException())
        assertEquals("9万", state.watching)
        verify(page).showDetails()
    }

    @Test
    fun loadsSubtitlesWhenTheyAreOn() {
        preferences.edit().putInt("showSubtitle", 1).apply()
        state.loadPreferences()
        start()
        answer("getPlayerInfoWbi", playerInfo(twoLanguages))
        verify(playerView).selectSubtitle(0)
        assertEquals(1, shown("showSubtitles").size)
        assertEquals("https://s/zh", asked("getSubtitle").single().first())
        answer("getSubtitle", json<SubtitleResponse>("""{"body":[{"content":"line"}]}"""))
        assertEquals(1, state.subtitleLines?.size)
        answer("getSubtitle", null)
        answer("getSubtitle", json<SubtitleResponse>("{}"))
        fail("getSubtitle", IOException())
        assertEquals(1, state.subtitleLines?.size)
    }

    @Test
    fun keepsSubtitlesOffByDefault() {
        start()
        page.playerView = null
        answer("getPlayerInfoWbi", playerInfo(twoLanguages))
        assertEquals(2, state.subtitle)
        assertTrue(asked("getSubtitle").isEmpty())
    }

    @Test
    fun keepsTheChosenLanguage() {
        start()
        answer("getPlayerInfoWbi", playerInfo(twoLanguages))
        state.chooseSubtitle(1)
        val first = callback("getSubtitle")
        state.chooseSubtitle(0)
        first.onResponse(json<SubtitleResponse>("""{"body":[{}]}"""))
        assertNull("the answer for the other language", state.subtitleLines)
        state.chooseSubtitle(1)
        answer("getPlayerInfoWbi", playerInfo(twoLanguages))
        assertEquals(1, state.subtitle)
        state.chooseSubtitle(2)
        answer("getPlayerInfoWbi", playerInfo(twoLanguages))
        assertEquals(2, state.subtitle)
    }

    @Test
    fun choosesTheSubtitleOfTheNextVideo() {
        val list = state.run {
            json<PlayerInfoDataWrapper>(twoLanguages).subtitle?.subtitles.orEmpty()
        }
        assertEquals(1, PlaybackCoordinator.subtitleIndex(list, "en", false))
        assertEquals(2, PlaybackCoordinator.subtitleIndex(list, "", true))
        assertEquals(0, PlaybackCoordinator.subtitleIndex(list, "fr", true))
        assertEquals(2, PlaybackCoordinator.subtitleIndex(list, null, false))
        val unnamed = listOf(SubtitleInfoModel())
        assertEquals(1, PlaybackCoordinator.subtitleIndex(unnamed, null, false))
    }

    @Test
    fun removesSubtitlesOfTheLastVideo() {
        start()
        state.chooseSubtitle(0)
        state.subtitleLines = emptyList<SubtitleModel>()
        answer("getPlayerInfoWbi", playerInfo("""{"subtitle":{"subtitles":[]}}"""))
        assertNull(state.subtitleLines)
        verify(page).showSubtitleButton(false)
        state.fragmentReference.clear()
        state.showSubtitles(null)
        state.showSubtitles(json<PlayerInfoDataWrapper>(twoLanguages).subtitle?.subtitles.orEmpty())
        assertEquals(2, state.subtitles?.size)
        verify(page).showSubtitleButton(false)
    }

    @Test
    fun asksTheOldInterfaceForSubtitles() {
        start()
        answer("getPlayerInfoWbi", null)
        fail("getPlayerInfoWbi", IOException())
        assertEquals(listOf<Any?>(1L, "BV1", 11L), asked("getPlayerInfo").single().dropLast(1))
        answer("getPlayerInfo", playerInfo(twoLanguages))
        assertEquals(2, state.subtitles?.size)
        answer("getPlayerInfo", null)
        fail("getPlayerInfo", IOException())
        assertNull(state.subtitles)
    }

    @Test
    fun asksForTheChoicesOfAnInteractiveVideo() {
        val player = mock(ExoPlayer::class.java)
        page.player = player
        start()
        val interactive = playerInfo("""{"interaction":{"graph_version":"7"}}""")
        answer("getPlayerInfoWbi", interactive)
        assertEquals(true, state.interactive)
        verify(player).seekTo(0L)
        val request = asked("getInteractionVideoInfo").single().dropLast(1)
        assertEquals(listOf<Any?>(1L, "BV1", "7", 0L), request)
        state.lastChoice = 5
        answer("getPlayerInfoWbi", interactive)
        assertEquals(5L, asked("getInteractionVideoInfo").last()[3])
        page.player = null
        start(video(2, 22))
        answer("getPlayerInfoWbi", json<BaseResponse<Any>>("""{"code":-1}"""))
        answer("getPlayerInfo", interactive)
        assertEquals("a new video starts over", 0L, asked("getInteractionVideoInfo").last()[3])
        answer("getPlayerInfo", playerInfo("""{"interaction":{}}"""))
        answer("getPlayerInfoWbi", playerInfo("""{"interaction":{"graph_version":""}}"""))
        assertEquals(3, asked("getInteractionVideoInfo").size)
    }

    @Test
    fun showsTheChoices() {
        start()
        answer("getPlayerInfoWbi", playerInfo("""{"interaction":{"graph_version":"7"}}"""))
        val story = json<BaseResponse<InteractionModel>>("""{"data":{"title":"story"}}""")
        answer("getInteractionVideoInfo", story)
        val choices = mock(InteractionVideoHandleView::class.java)
        page.interaction = choices
        answer("getInteractionVideoInfo", null)
        fail("getInteractionVideoInfo", IOException())
        verify(choices, never()).setCurrentCid(11)
        answer("getInteractionVideoInfo", story)
        verify(choices).visibility = View.VISIBLE
        verify(choices).setCurrentCid(11)
        verify(choices).setModel(story.data)
        `when`(page.isOpen).thenReturn(false)
        answer("getInteractionVideoInfo", story)
        playing.cid = 12
        answer("getInteractionVideoInfo", story)
        state.video = video(2, 22)
        answer("getInteractionVideoInfo", story)
        state.video = null
        state.fragmentReference.clear()
        answer("getInteractionVideoInfo", story)
        verify(choices).setCurrentCid(11)
    }

    @Test
    fun goesOnInTheLastWatchedPart() {
        val last = playerInfo("""{"last_play_cid":12}""")

        fun start(more: () -> Unit = {}) {
            state.parts = json("""[{"cid":11},{"cid":12}]""")
            start(video())
            state.resumeAnyPart = true
            more()
            answer("getPlayerInfoWbi", last)
        }
        start()
        assertEquals(12L, playing.cid)
        assertEquals(true, state.resume)
        assertEquals(1, shown("toast").size)
        start { state.kind = MediaKind.SERIES }
        assertEquals("episodes share a number", 11L, playing.cid)
        state.kind = MediaKind.VIDEO
        start { state.parts = null }
        assertEquals("unknown part", 11L, playing.cid)
        start { state.resumeAnyPart = false }
        assertEquals(11L, playing.cid)
        start(video(cid = 12))
        state.resumeAnyPart = true
        answer("getPlayerInfoWbi", last)
        assertEquals("already there", 1, shown("toast").size)
    }
}
