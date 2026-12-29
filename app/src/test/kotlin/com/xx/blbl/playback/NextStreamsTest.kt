package com.xx.blbl.playback

import android.os.Looper
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

private const val VIDEO = "getVideoPlayInfoWbi"
private const val SERIES = "getVideoPlayPgcInfo"
private const val STREAMS = """{"dash":{"video":[{"base_url":"https://v","codecs":"avc"}]}}"""

/** The streams of what plays next are asked for before the current video ends. */
class NextStreamsTest : PlaybackTest() {
    private val part = json<VideoPvModel>("""{"cid":12}""")

    private fun playable() =
        answer(VIDEO, json<BaseResponse<PlayInfoModel>>("""{"code":0,"data":$STREAMS}"""))

    private fun start() {
        play(video())
        playable()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun playing() = shown("playVideo").size

    @Test
    fun playsTheNextPartWithoutAskingAgain() {
        start()
        state.prepareNext(part)
        assertEquals(listOf<Any?>(1L, "BV1", 12L, 80, 4048, 1), asked(VIDEO).last().dropLast(1))
        playable()
        assertEquals("the current one plays on", 1, playing())
        state.playEpisode(part)
        assertEquals("not while the player reports the end", 1, playing())
        idle()
        assertEquals(2, playing())
        assertEquals(2, asked(VIDEO).size)
        state.loadCurrentMedia()
        assertEquals("addresses are used once", 3, asked(VIDEO).size)
    }

    @Test
    fun playsTheNextEpisodeWithoutAskingAgain() {
        val body = """{"code":0,"result":$STREAMS}"""
        play(json("""{"epid":1,"aid":10,"bvid":"BV1","cid":100}"""))
        answer(SERIES, json<Base2Response<PlayInfoModel>>(body))
        val next = json<EpisodeModel>("""{"id":2,"aid":20,"bvid":"BV2","cid":200}""")
        state.prepareNext(next)
        val request = asked(SERIES).last().dropLast(1)
        assertEquals(listOf<Any?>(20L, "BV2", 2L, 200L, 80, 4048, 1), request)
        answer(SERIES, json<Base2Response<PlayInfoModel>>(body))
        state.playEpisode(next)
        idle()
        assertEquals(2, playing())
        assertEquals(2, asked(SERIES).size)
    }

    @Test
    fun playsTheNextVideoOfACollectionWithoutAskingAgain() {
        start()
        val next = json<UgcEpisodeModel>("""{"aid":3,"bvid":"BV3","cid":31}""")
        state.prepareNext(next)
        playable()
        state.playEpisode(next)
        idle()
        assertEquals(2, playing())
        assertEquals(2, asked(VIDEO).size)
    }

    @Test
    fun asksAgainForAnythingElse() {
        start()
        state.prepareNext(part)
        playable()
        state.playEpisode(json<VideoPvModel>("""{"cid":13}"""))
        assertEquals(13L, asked(VIDEO).last()[2])
        assertEquals(1, playing())
    }

    @Test
    fun asksAgainWhenTheEarlyRequestDidNotHelp() {
        val answers = listOf(
            { fail(VIDEO, IOException()) },
            { answer(VIDEO, json<BaseResponse<PlayInfoModel>>("""{"code":-404}""")) },
            { }
        )
        for (early in answers) {
            start()
            state.prepareNext(part)
            val before = asked(VIDEO).size
            early()
            assertTrue("the current one plays on", shown("showPlaybackRequestError").isEmpty())
            state.playEpisode(part)
            assertEquals(before + 1, asked(VIDEO).size)
        }
    }

    @Test
    fun asksNothingWithoutANumber() {
        start()
        state.prepareNext(null)
        state.prepareNext(json<VideoPvModel>("{}"))
        state.video = null
        state.prepareNext(part)
        assertEquals(1, asked(VIDEO).size)
    }
}
