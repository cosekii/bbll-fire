package com.xx.blbl.playback

import com.xx.blbl.R
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.ui.MainActivity
import java.io.IOException
import java.net.SocketException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class SeriesTest : PlaybackTest() {
    private fun link(path: String): VideoModel =
        json("""{"redirect_url":"https://www.bilibili.com/bangumi/play/$path"}""")

    private fun episode(id: Long) =
        """{"id":$id,"aid":${id * 10},"bvid":"BV$id","cid":${id * 100},"duration":600000}"""

    private fun series(more: String = ""): Base2Response<EpisodesDetailModel> = json(
        """{"code":0,"result":{"season_id":5,"title":"series","cover":"cover","type":4,
        "episodes":[${episode(1)},${episode(2)},${episode(3)}]$more}}"""
    )

    private fun progress(episode: Long, seconds: Long) =
        ""","user_status":{"progress":{"last_ep_id":$episode,"last_time":$seconds}}"""

    private fun answerStream(text: String) =
        answer("getVideoPlayPgcInfo", json<Base2Response<PlayInfoModel>>(text))

    private fun error() = shown("showPlaybackRequestError").single().single()

    @Test
    fun readsTheEpisodeFromALink() {
        play(link("ep7"))
        assertEquals(MediaKind.SERIES, state.kind)
        assertEquals(listOf<Any?>(null, 7L), asked("getVideoEpisodes").last().dropLast(1))
        play(link("ss8"))
        assertEquals(listOf<Any?>(8L, null), asked("getVideoEpisodes").last().dropLast(1))
    }

    @Test
    fun survivesBrokenLinks() {
        play(link("epX"))
        assertEquals(listOf<Any?>(null, null), asked("getVideoEpisodes").last().dropLast(1))
        play(json("""{"aid":1,"cid":2,"redirect_url":"no link"}"""))
        assertEquals(MediaKind.VIDEO, state.kind)
        play(json("""{"aid":1,"cid":2,"redirect_url":"https://www.bilibili.com/video/BV1"}"""))
        assertEquals(MediaKind.VIDEO, state.kind)
        assertEquals(2, asked("getVideoPv").size)
    }

    @Test
    fun playsTheAskedEpisode() {
        play(json("""{"epid":2}"""))
        answer("getVideoEpisodes", series())
        assertEquals(5L, playing.sid)
        assertEquals("series", playing.title)
        assertEquals("cover", playing.pic)
        assertEquals(4, state.seriesType)
        assertEquals(3, state.seriesEpisodes?.size)
        val request = asked("getVideoPlayPgcInfo").single().dropLast(1)
        assertEquals(listOf<Any?>(20L, "BV2", 2L, 200L, 80, 4048, 1), request)
    }

    @Test
    fun playsTheAskedNumberOrTheLastEpisode() {
        state.startEpisode = 1
        play(json("""{"sid":5,"pic":"own"}"""))
        answer("getVideoEpisodes", series())
        assertEquals(200L, playing.cid)
        assertEquals("own", playing.pic)
        state.startEpisode = 0
        play(json("""{"sid":5}"""))
        answer("getVideoEpisodes", series())
        assertEquals(300L, playing.cid)
    }

    @Test
    fun keepsAKnownEpisode() {
        play(json("""{"epid":1,"aid":1,"bvid":"BV1","cid":42}"""))
        answer("getVideoEpisodes", series())
        assertEquals(42L, playing.cid)
    }

    @Test
    fun startsAKnownEpisodeBeforeTheListArrives() {
        play(json("""{"epid":2,"aid":20,"cid":200}"""))
        assertEquals(1, asked("getVideoPlayPgcInfo").size)
        answer("getVideoEpisodes", series())
        assertEquals("series", playing.title)
        assertEquals(3, state.seriesEpisodes?.size)
        assertEquals("only once", 1, asked("getVideoPlayPgcInfo").size)
    }

    /** The streams were asked for at the same time and say by themselves whether they failed. */
    @Test
    fun keepsPlayingAKnownEpisodeWhenTheListFails() {
        `when`(page.retryStart(any())).thenReturn(true)
        play(json("""{"epid":2,"aid":20,"cid":200}"""))
        fail("getVideoEpisodes", SocketException())
        assertEquals(1, asked("getVideoPlayPgcInfo").size)
        verify(page, never()).retryStart(any())
    }

    /** Trailers and clips are episodes too, in lists of their own. */
    @Test
    fun playsAnExtraAmongItsOwnKind() {
        val upload = """{"id":8,"aid":80,"cid":0}"""
        val more = ""","section":[{},{"episodes":[$upload]},
            {"episodes":[${episode(7)},${episode(8)}]}]"""
        for (asked in listOf("""{"epid":8}""", """{"epid":8,"aid":80,"cid":800}""")) {
            play(json(asked))
            answer("getVideoEpisodes", series(more))
            assertEquals(800L, playing.cid)
            assertEquals(8L, playing.epid)
            assertEquals(listOf(7L, 8L), state.seriesEpisodes?.map { it.id })
        }
    }

    private fun resume(video: String, more: String): Pair<Long, Long> {
        state.startPosition = 0
        state.resume = true
        play(json(video))
        answer("getVideoEpisodes", series(more))
        return playing.epid to state.startPosition
    }

    @Test
    fun goesOnWithTheLastWatchedEpisode() {
        val any = """{"sid":5}"""
        assertEquals(2L to 60_000L, resume(any, progress(2, 60)))
        assertEquals("a finished one", 3L to 0L, resume(any, progress(2, -1)))
        assertEquals("nearly finished", 3L to 0L, resume(any, progress(2, 595)))
        assertEquals("the last one, finished", 3L to 0L, resume(any, progress(3, -1)))
        assertEquals("nothing watched", 1L to 0L, resume(any, ""))
        assertEquals("no progress", 1L to 0L, resume(any, ""","user_status":{}"""))
        assertEquals("unknown episode", 1L to 0L, resume(any, progress(9, 60)))
    }

    @Test
    fun goesOnInTheAskedEpisodeOnly() {
        assertEquals(2L to 60_000L, resume("""{"epid":2}""", progress(2, 60)))
        assertEquals(2L to 0L, resume("""{"epid":2}""", progress(1, 60)))
        assertEquals(2L to 0L, resume("""{"epid":2}""", progress(2, -1)))
    }

    @Test
    fun startsTheStreamWhenTheListFails() {
        play(json("""{"epid":2,"cid":200}"""))
        fail("getVideoEpisodes", IOException())
        assertEquals(1, asked("getVideoPlayPgcInfo").size)
        assertNull(lastToast())
        state.reload()
        answer("getVideoEpisodes", null)
        state.reload()
        answer("getVideoEpisodes", json<Base2Response<Any>>("""{"code":-404,"message":"gone"}"""))
        assertEquals(3, asked("getVideoPlayPgcInfo").size)
        assertNull(lastToast())
    }

    @Test
    fun saysWhyTheListFailedWhileTheAppIsOpen() {
        val activity = mock(MainActivity::class.java)
        `when`(activity.applicationContext).thenReturn(app)
        `when`(activity.getString(R.string.no_connection)).thenReturn("offline")
        state.context = activity
        play(json("""{"epid":2,"cid":200}"""))
        fail("getVideoEpisodes", IOException())
        assertEquals("offline", lastToast())
        state.reload()
        answer("getVideoEpisodes", json<Base2Response<Any>>("""{"code":-404,"message":"gone"}"""))
        assertEquals("gone（-404）", lastToast())
        play(video())
        answer(
            "getVideoPv",
            json<Base2Response<Any>>("""{"code":-1,"message":"parts"}""").asParts()
        )
        assertEquals("parts（-1）", lastToast())
        state.reload()
        `when`(activity.isFinishing).thenReturn(true)
        answer("getVideoPv", json<Base2Response<Any>>("""{"code":-1,"message":"late"}""").asParts())
        play(json("""{"epid":2,"cid":200}"""))
        fail("getVideoEpisodes", IOException())
        state.reload()
        answer("getVideoEpisodes", null)
        assertEquals("parts（-1）", lastToast())
    }

    private fun Base2Response<Any>.asParts() = json<com.xx.blbl.network.response.BaseResponse<Any>>(
        """{"code":$code,"message":"$message"}"""
    )

    @Test
    fun waitsForTheNetwork() {
        `when`(page.retryStart(any())).thenReturn(true)
        play(json("""{"epid":2,"cid":200}"""))
        fail("getVideoEpisodes", SocketException())
        assertTrue(asked("getVideoPlayPgcInfo").isEmpty())
        state.loadCurrentMedia()
        fail("getVideoPlayPgcInfo", SocketException())
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    @Test
    fun ignoresAnswersForAnotherVideo() {
        val changes = listOf(
            { state.video = video() },
            { state.video = null },
            { `when`(page.isOpen).thenReturn(false) }
        )
        val answers = listOf<(NetResultCallback<Any?>) -> Unit>(
            { it.onFailure(IOException()) },
            { it.onResponse(null) }
        )
        for (change in changes) {
            for (answer in answers) {
                `when`(page.isOpen).thenReturn(true)
                play(json("""{"epid":2,"cid":200}"""))
                state.loadCurrentMedia()
                change()
                answer(callback("getVideoEpisodes"))
                answer(callback("getVideoPlayPgcInfo"))
            }
        }
        assertEquals(6, asked("getVideoPlayPgcInfo").size)
        assertTrue(shown("showPlaybackRequestError").isEmpty())
    }

    private fun startEpisode() {
        state.video = json("""{"epid":2,"cid":200}""")
        state.loadCurrentMedia()
    }

    @Test
    fun startsTheEpisode() {
        startEpisode()
        val dash = """{"video":[{"base_url":"https://v","codecs":"avc"}]}"""
        answerStream("""{"code":0,"result":{"dash":$dash}}""")
        assertEquals(1, shown("playVideo").size)
    }

    @Test
    fun showsTheVerificationPage() {
        startEpisode()
        answerStream("""{"code":0,"result":{"v_voucher":"voucher"}}""")
        verify(page).showPlaybackVerification()
    }

    @Test
    fun saysThatTheStreamIsMissing() {
        startEpisode()
        answerStream("""{"code":0}""")
        assertEquals(text(R.string.playback_no_stream), error())
    }

    @Test
    fun saysWhyTheEpisodeWasRefused() {
        startEpisode()
        answerStream("""{"code":-10403,"message":"members only"}""")
        assertEquals("members only（-10403）", error())
    }

    @Test
    fun saysWhyTheEpisodeCouldNotBeLoaded() {
        startEpisode()
        fail("getVideoPlayPgcInfo", IOException())
        assertEquals(text(R.string.no_connection), error())
    }
}
