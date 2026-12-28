package com.xx.blbl.playback

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.network.NetworkManager
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.PlayerInfoDataWrapper
import com.xx.blbl.ui.view.interaction.InteractionVideoHandleView
import java.io.IOException
import java.net.ServerSocket
import java.net.SocketException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import retrofit2.Call

class LoadingTest : PlaybackTest() {
    private fun parts(vararg cids: Long): BaseResponse<List<VideoPvModel>> =
        json("""{"code":0,"data":${cids.map { """{"cid":$it}""" }}}""")

    private fun answerPlayInfo(method: String, text: String) =
        answer(method, json<BaseResponse<PlayInfoModel>>(text))

    private fun error() = shown("showPlaybackRequestError").single().single()

    @Test
    fun asksForThePartsThenForTheStream() {
        play(video())
        assertEquals(MediaKind.VIDEO, state.kind)
        assertEquals(listOf<Any?>(1L, "BV1"), asked("getVideoPv").single().dropLast(1))
        answer("getVideoPv", parts(11, 12))
        assertEquals(listOf(11L, 12L), state.videoParts().map { it.cid })
        assertEquals(1, shown("updateEpisodeHeader").size)
        val request = asked("getVideoPlayInfoWbi").single().dropLast(1)
        assertEquals(listOf<Any?>(1L, "BV1", 11L, 80, 4048, 1), request)
        val dash = """{"video":[{"base_url":"https://v","codecs":"avc"}]}"""
        answerPlayInfo("getVideoPlayInfoWbi", """{"code":0,"data":{"dash":$dash}}""")
        assertEquals(1, shown("playVideo").size)
    }

    @Test
    fun connectsToTheMediaServersWhileItAsks() = ServerSocket(0).use { server ->
        server.soTimeout = 5000
        val host = "http://127.0.0.1:${server.localPort}"
        MediaHosts.remember(listOf("$host/v?sign=secret", "$host/other"))
        val kept = AppController.instance().getSharedPreferences("BLBL", 0)
        assertEquals("only the host is kept", host, kept.getString("mediaHosts", ""))
        play(video())
        val request = server.accept().getInputStream().bufferedReader().readLine()
        assertEquals("HEAD / HTTP/1.1", request)
        assertEquals("the addresses are still asked for", 1, asked("getVideoPv").size)
    }

    @Test
    fun asksForAKnownPartWithoutWaitingForTheList() {
        play(video())
        assertEquals(1, asked("getVideoPlayInfoWbi").size)
        answer("getVideoPv", parts(11, 12))
        assertEquals(1, asked("getVideoPlayInfoWbi").size)
        assertEquals(listOf(11L, 12L), state.videoParts().map { it.cid })
    }

    @Test
    fun findsTheLastPartInAListThatComesLate() {
        state.resumeAnyPart = true
        play(video())
        state.onPlayInfo(playInfo())
        answer(
            "getPlayerInfoWbi",
            json<BaseResponse<PlayerInfoDataWrapper>>(
                """{"code":0,"data":{"last_play_cid":12}}"""
            )
        )
        assertEquals(11L, playing.cid)
        answer("getVideoPv", parts(11, 12))
        assertEquals(12L, playing.cid)
    }

    @Test
    fun findsThePartOfVideosWithoutOne() {
        play(video(cid = 0))
        answer("getVideoPv", parts(0, 21, 22))
        assertEquals(21L, playing.cid)
    }

    @Test
    fun startsAtTheAskedPart() {
        state.startEpisode = 2
        play(video(cid = 0))
        answer("getVideoPv", parts(20, 21, 22))
        assertEquals(22L, playing.cid)
        assertEquals(0, state.startEpisode)
    }

    @Test
    fun ignoresAPartThatDoesNotExist() {
        state.startEpisode = 9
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
        fail("getVideoPv", SocketException())
        verify(page, never()).retryStart(any())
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
        play(video(cid = 0))
        fail("getVideoPv", SocketException())
        assertTrue(asked("getVideoPlayInfoWbi").isEmpty())
        state.requestVodPlayback()
        fail("getVideoPlayInfoWbi", SocketException())
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    @Test
    fun ignoresPartsOfAnotherVideo() {
        play(video(cid = 0))
        val late = callback("getVideoPv")
        state.video = video(2, 22)
        late.onResponse(parts(11))
        play(video(cid = 0))
        val failed = callback("getVideoPv")
        state.video = video(2, 22)
        failed.onFailure(IOException())
        assertTrue(state.videoParts().isEmpty())
        assertTrue(asked("getVideoPlayInfoWbi").isEmpty())
        assertNull(lastToast())
    }

    @Test
    fun ignoresAnswersAfterThePageIsGone() {
        play(video(cid = 0))
        val late = callback("getVideoPv")
        play(video(cid = 0))
        `when`(page.isOpen).thenReturn(false)
        late.onResponse(parts(11))
        fail("getVideoPv", IOException())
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
        state.requestVodPlayback()
        answer("getVideoPlayInfoWbi", null)
        state.requestVodPlayback()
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
        state.leaveVideo()
        playing.cid = 12
        answer("getVideoPlayInfoWbi", null)
        for (next in listOf(video(2, 11), null)) {
            state.video = video()
            state.requestVodPlayback()
            state.video = next
            answer("getVideoPlayInfoWbi", null)
        }
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    @Test
    fun cancelsTheRequestsOfTheVideoItLeaves() {
        play(video(cid = 0))
        verify(request, never()).cancel()
        state.video = video(2, 22)
        verify(request).cancel()
        play(video(cid = 0))
        answer("getVideoPv", parts(11))
        verify(request).cancel()
        state.requestVodPlayback()
        verify(request, times(2)).cancel()
        state.leaveVideo()
        verify(request, times(3)).cancel()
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
            state.startPosition = 0
            state.resume = true
            state.video = video()
            val last = ""","last_play_cid":$cid,"last_play_time":$position"""
            state.onPlayInfo(playInfo(more = last))
            return state.startPosition
        }
        assertEquals(60_000L, start(11, 60_000))
        assertEquals(0L, start(12, 60_000))
        assertEquals(0L, start(11, 595_000))
        assertEquals(0L, start(11, 0))
        state.onPlayInfo(playInfo(more = ""","last_play_cid":11,"last_play_time":60000"""))
        assertEquals(0L, state.startPosition)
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
        state.startPosition = 5
        state.resumeAnyPart = true
        state.leaveVideo()
        verify(page).stopVideo()
        assertNull(state.playInfo)
        assertEquals(0L, state.startPosition)
        assertEquals(false, state.resumeAnyPart)
    }

    @Test
    fun hidesTheChoicesOfTheLastVideo() {
        val choices = mock(InteractionVideoHandleView::class.java)
        page.interaction = choices
        state.interactive = true
        play(video())
        verify(choices).visibility = View.GONE
        assertEquals(false, state.interactive)
    }

    @Test
    fun keepsTheCollectionOnReload() {
        play(video(more = ""","ugc_season":{"title":"all","sections":[]}"""))
        val collection = state.collection
        state.video = video()
        state.reload()
        assertSame(collection, state.collection)
        assertEquals(2, asked("getVideoPv").size)
    }
}
