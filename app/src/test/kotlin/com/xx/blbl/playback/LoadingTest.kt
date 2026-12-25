package com.xx.blbl.playback

import android.view.View
import com.xx.blbl.R
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.view.interaction.InteractionVideoHandleView
import java.io.IOException
import java.net.SocketException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class LoadingTest : PlaybackTest() {
    private fun parts(vararg cids: Long): BaseResponse<List<VideoPvModel>> =
        json("""{"code":0,"data":${cids.map { """{"cid":$it}""" }}}""")

    private fun answerPlayInfo(method: String, text: String) =
        answer(method, json<BaseResponse<PlayInfoModel>>(text))

    private fun error() = shown("showPlaybackRequestError").single().single()

    @Test
    fun asksForThePartsThenForTheStream() {
        play(video())
        assertEquals(0, state.f12278V)
        assertEquals(listOf<Any?>(1L, "BV1"), asked("getVideoPv").single().dropLast(1))
        answer("getVideoPv", parts(11, 12))
        assertEquals(listOf(11L, 12L), state.videoParts().map { it.cid })
        assertEquals(1, shown("updateEpisodeHeader").size)
        val request = asked("getVideoPlayInfoWbi").single().dropLast(1)
        assertEquals(listOf<Any?>(1L, "BV1", 11L, 80, 4048, 1), request)
        val dash = """{"video":[{"base_url":"https://v","codecs":"avc"}]}"""
        answerPlayInfo("getVideoPlayInfoWbi", """{"code":0,"data":{"dash":$dash}}""")
        assertEquals(1, shown("Y").size)
    }

    @Test
    fun findsThePartOfVideosWithoutOne() {
        play(video(cid = 0))
        answer("getVideoPv", parts(0, 21, 22))
        assertEquals(21L, playing.cid)
    }

    @Test
    fun startsAtTheAskedPart() {
        state.f12290e0 = 2
        play(video(cid = 0))
        answer("getVideoPv", parts(20, 21, 22))
        assertEquals(22L, playing.cid)
        assertEquals(0, state.f12290e0)
    }

    @Test
    fun ignoresAPartThatDoesNotExist() {
        state.f12290e0 = 9
        play(video(cid = 0))
        answer("getVideoPv", parts(20, 21))
        assertEquals(20L, playing.cid)
    }

    @Test
    fun saysWhenThereIsNoPart() {
        play(video(cid = 0))
        answer("getVideoPv", parts())
        assertEquals(text(R.string.playback_no_stream), error())
        assertTrue(asked("getVideoPlayInfoWbi").isEmpty())
    }

    @Test
    fun saysWhyThePartsWereRefused() {
        play(video(cid = 0))
        answer("getVideoPv", json<BaseResponse<Any>>("""{"code":-404,"message":"gone"}"""))
        assertEquals("gone（-404）", error())
    }

    @Test
    fun playsAKnownPartWithoutTheList() {
        play(video())
        answer("getVideoPv", json<BaseResponse<Any>>("""{"code":-404,"message":"gone"}"""))
        assertEquals(1, asked("getVideoPlayInfoWbi").size)
        assertNull(lastToast())
    }

    @Test
    fun playsAKnownPartAfterAFailedList() {
        play(video())
        fail("getVideoPv", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        assertEquals(1, asked("getVideoPlayInfoWbi").size)
    }

    @Test
    fun saysWhyThePartsCouldNotBeLoaded() {
        play(video(cid = 0))
        fail("getVideoPv", IOException())
        assertEquals(text(R.string.no_connection), error())
    }

    @Test
    fun waitsForTheNetwork() {
        `when`(page.retryStart(any())).thenReturn(true)
        play(video())
        fail("getVideoPv", SocketException())
        assertTrue(asked("getVideoPlayInfoWbi").isEmpty())
        state.requestVodPlayback()
        fail("getVideoPlayInfoWbi", SocketException())
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    @Test
    fun ignoresPartsOfAnotherVideo() {
        play(video())
        val late = callback("getVideoPv")
        state.video = video(2, 22)
        late.onResponse(parts(11))
        late.onFailure(IOException())
        assertTrue(state.videoParts().isEmpty())
        assertTrue(asked("getVideoPlayInfoWbi").isEmpty())
        assertNull(lastToast())
    }

    @Test
    fun ignoresAnswersAfterThePageIsGone() {
        play(video())
        val late = callback("getVideoPv")
        `when`(page.q()).thenReturn(false)
        late.onResponse(parts(11))
        late.onFailure(IOException())
        state.requestVodPlayback()
        assertTrue(asked("getVideoPlayInfoWbi").isEmpty())
    }

    @Test
    fun asksTheOldInterfaceWhenStreamsAreMissing() {
        state.video = video()
        state.requestVodPlayback()
        answerPlayInfo("getVideoPlayInfoWbi", """{"code":0,"data":{}}""")
        val request = asked("getVideoPlayInfo").single().dropLast(1)
        assertEquals(listOf<Any?>(1L, "BV1", 11L, 80, 4048, 1), request)
        answerPlayInfo("getVideoPlayInfo", """{"code":0}""")
        assertEquals(text(R.string.playback_no_stream), error())
    }

    @Test
    fun saysWhyAVideoWasRefused() {
        state.video = video()
        state.requestVodPlayback()
        answerPlayInfo("getVideoPlayInfoWbi", """{"code":-10403,"message":"not here"}""")
        assertEquals("not here", error())
    }

    @Test
    fun saysThatTheRequestFailedWithoutAReason() {
        val failed = text(R.string.playback_request_failed)
        state.video = video()
        state.requestVodPlayback()
        answerPlayInfo("getVideoPlayInfoWbi", """{"code":-1}""")
        answer("getVideoPlayInfoWbi", null)
        fail("getVideoPlayInfoWbi", IOException())
        assertEquals(List(3) { listOf<Any?>(failed) }, shown("showPlaybackRequestError"))
    }

    @Test
    fun showsTheVerificationPage() {
        state.video = video()
        state.requestVodPlayback()
        answerPlayInfo("getVideoPlayInfoWbi", """{"code":0,"data":{"v_voucher":"voucher"}}""")
        verify(page).showPlaybackVerification()
    }

    @Test
    fun ignoresStreamsThatWereNotAskedForLast() {
        state.video = video()
        state.requestVodPlayback()
        val first = callback("getVideoPlayInfoWbi")
        state.requestVodPlayback()
        first.onFailure(IOException())
        first.onResponse(null)
        val second = callback("getVideoPlayInfoWbi")
        playing.cid = 12
        second.onResponse(null)
        state.video = video(2, 11)
        second.onResponse(null)
        state.video = null
        second.onResponse(null)
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    @Test
    fun doesNothingWithoutAVideo() {
        state.loadVideoDetails()
        state.loadCurrentMedia()
        state.requestVodPlayback()
        assertTrue(mockitoCalls().isEmpty())
    }

    private fun mockitoCalls() = org.mockito.Mockito.mockingDetails(network).invocations

    @Test
    fun goesOnWhereTheAccountStopped() {
        fun start(cid: Long, position: Long): Long {
            state.f12289d0 = 0
            state.resume = true
            state.video = video()
            val last = ""","last_play_cid":$cid,"last_play_time":$position"""
            state.onPlayInfo(playInfo(more = last))
            return state.f12289d0
        }
        assertEquals(60_000L, start(11, 60_000))
        assertEquals(0L, start(12, 60_000))
        assertEquals(0L, start(11, 595_000))
        assertEquals(0L, start(11, 0))
        state.onPlayInfo(playInfo(more = ""","last_play_cid":11,"last_play_time":60000"""))
        assertEquals(0L, state.f12289d0)
    }

    @Test
    fun fillsInTheMissingNumber() {
        play(json("""{"bvid":"BV17x411w7KC","cid":1}"""))
        assertEquals(170001L, playing.aid)
        play(json("""{"aid":170001,"cid":1}"""))
        assertEquals("BV17x411w7KC", playing.bvid)
        play(json("""{"cid":1}"""))
        assertEquals(0L, playing.aid)
    }

    @Test
    fun leavesTheOldVideoBehind() {
        state.video = video()
        state.playInfo = playInfo()
        state.f12289d0 = 5
        state.resumeAnyPart = true
        state.leaveVideo()
        verify(page).stopVideo()
        assertNull(state.playInfo)
        assertEquals(0L, state.f12289d0)
        assertEquals(false, state.resumeAnyPart)
    }

    @Test
    fun hidesTheChoicesOfTheLastVideo() {
        val choices = mock(InteractionVideoHandleView::class.java)
        page.f9693F0 = choices
        state.f12306t0 = true
        play(video())
        verify(choices).visibility = View.GONE
        assertEquals(false, state.f12306t0)
    }

    @Test
    fun keepsTheCollectionOnReload() {
        play(video(more = ""","ugc_season":{"title":"all","sections":[]}"""))
        val collection = state.d
        state.video = video()
        state.reload()
        assertSame(collection, state.d)
        assertEquals(2, asked("getVideoPv").size)
    }
}
