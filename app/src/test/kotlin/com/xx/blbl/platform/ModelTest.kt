package com.xx.blbl.platform

import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.playback.AppTest
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What becomes of the answers of Bilibili, and the video to continue. */
class ModelTest : AppTest() {
    private val saved get() = app.getSharedPreferences("continue_watching", 0)

    @After
    fun signOut() {
        AppController.state().signedIn = false
        AppController.state().userId = 0
    }

    private fun describe(video: VideoModel) = video.run {
        listOf(aid, bvid, cid, epid, title, pic, redirect_url, progress) +
            owner?.let { listOf(it.mid, it.name, it.face) }.orEmpty()
    }

    @Test
    fun readsTheHistory() {
        val text = """{"bvid":"outer","title":"t","cover":"c","uri":"u","progress":7,
            "author_mid":"5","author_name":"n","author_face":"f"%s}"""
        val inner = ""","history":{"oid":1,"bvid":"inner","cid":2,"epid":3}"""
        val full = json<HistoryVideoModel>(text.format(inner))
        val plain = json<HistoryVideoModel>(text.format(""","history":null"""))
        val expected = listOf(1L, "inner", 2L, 3L, "t", "c", "u", 7000L, "5", "n", "f")
        assertEquals(expected, describe(VideoModelMapper.fromHistory(full)))
        assertEquals("outer", VideoModelMapper.fromHistory(plain).bvid)
        val list = VideoModelMapper.fromHistoryList(arrayListOf(full, plain))
        assertEquals(expected, describe(list[0] as VideoModel))
        assertEquals(2, list.size)
    }

    @Test
    fun readsSearchResults() {
        val video = VideoModelMapper.fromSearch(
            json(
                """{"aid":1,"bvid":"b","pic":"//p","title":"<em class=\"k\">A</em> &amp; B",
                "arcurl":"u","mid":"5","upic":"f","author":"n"}"""
            )
        )
        val expected = listOf(1L, "b", 0L, 0L, "A & B", "https://p", "u", 0L, "5", "n", "f")
        assertEquals(expected, describe(video))
        val room = VideoModelMapper.fromSearch(
            json("""{"roomid":9,"title":"r","uname":"host","author":"other","aid":3}""")
        )
        assertEquals(9L, room.aid)
        assertEquals("https://live.bilibili.com/9", room.redirect_url)
        assertEquals("host", room.owner?.name)
    }

    private fun refusal(code: Int, message: String? = null) = checkNotNull(
        ApiFailure.fromResponse(json<BaseBaseResponse>("""{"code":$code,"message":"$message"}"""))
    )

    @Test
    fun explainsFailures() {
        fun error(failure: Throwable?) = RequestMessages.error(app, failure)
        assertEquals("稿件不可见（-404）", error(refusal(-404, "稿件不可见")))
        assertEquals("${text(R.string.net_error)}（-404）", error(refusal(-404, " ")))
        assertEquals(text(R.string.net_error), error(ApiFailure.fromResponse(null)))
        assertEquals(text(R.string.no_connection), error(IOException()))
        assertEquals(text(R.string.request_timeout), error(SocketTimeoutException("timeout")))
        assertEquals(text(R.string.request_timeout), error(SocketTimeoutException()))
        assertEquals(text(R.string.need_sign_in), error(Exception("No cookies")))
        assertEquals(text(R.string.need_sign_in), error(Exception("Missing bilibili csrf")))
        assertEquals(text(R.string.net_error), error(Exception("other")))
        assertEquals(text(R.string.expired), error(refusal(-101, "账号未登录")))
        assertEquals(text(R.string.expired), error(refusal(-101)))
        assertEquals(text(R.string.net_error), error(null))
        assertEquals(text(R.string.net_error), RequestMessages.text(app, null))
        assertEquals("said", RequestMessages.text(app, "said"))
    }

    @Test
    fun tellsWhenBilibiliLimitsRequests() {
        val failure = refusal(-352)
        val signedOut = app.getString(R.string.request_limited_signed_out, -352)
        assertEquals(signedOut, RequestMessages.error(app, failure))
        AppController.state().signedIn = true
        val signedIn = app.getString(R.string.request_limited_message, -352)
        assertEquals(signedIn, RequestMessages.error(app, failure))
        assertTrue(listOf(-351, -352, -412).all { RequestMessages.limited(refusal(it)) })
        assertFalse(RequestMessages.limited(refusal(-404)))
        assertFalse(RequestMessages.limited(IOException()))
    }

    private fun watched(cid: Long = 11, more: String = "") = json<VideoModel>(
        """{"aid":1,"bvid":"BV17x411w7KC","cid":$cid,"title":"t","pic":"p","duration":600$more}"""
    )

    @Test
    fun continuesAVideo() {
        val owner = ""","owner":{"mid":"5","name":"n","face":"f"},"stat":{"view":8},"pubdate":9"""
        ContinueWatching.save(watched(more = owner), 30_000, 600_000)
        val video = checkNotNull(ContinueWatching.load())
        val expected =
            listOf(1L, "BV17x411w7KC", 11L, 0L, "t", "p", "", 30_000L, "5", "n", "f")
        assertEquals(expected, describe(video))
        assertEquals(listOf(600L, 9L, 8L), listOf(video.duration, video.pubdate, video.stat?.view))
    }

    @Test
    fun ignoresAShortLook() {
        ContinueWatching.save(watched(), 29_999, 600_000)
        assertNull(ContinueWatching.load())
        saved.edit().putString("video_0", ContinueWatching.encode(watched(), 29_999)).commit()
        assertNull(ContinueWatching.load())
    }

    @Test
    fun forgetsAFinishedVideo() {
        ContinueWatching.save(watched(), 40_000, 600_000)
        ContinueWatching.save(watched(cid = 12), 595_000, 600_000)
        assertEquals(11L, ContinueWatching.load()?.cid)
        ContinueWatching.save(watched(), 594_999, 600_000)
        assertEquals(594_999L, ContinueWatching.load()?.progress)
        ContinueWatching.save(watched(), 595_000, 600_000)
        assertNull(ContinueWatching.load())
        ContinueWatching.save(watched(), 595_000, 600_000)
        assertNull(ContinueWatching.load())
        ContinueWatching.save(watched(), 595_000, 0)
        assertNotNull(ContinueWatching.load())
    }

    @Test
    fun keepsOneVideoPerAccount() {
        ContinueWatching.save(watched(), 40_000, 0)
        AppController.state().userId = 7
        assertNull(ContinueWatching.load())
    }

    @Test
    fun refusesWhatCannotBePlayedAgain() {
        assertNull(ContinueWatching.encode(null, 40_000))
        assertNull(ContinueWatching.encode(watched(cid = 0), 40_000))
        assertNull(ContinueWatching.encode(video(aid = 0), 40_000))
        assertNull(ContinueWatching.encode(video(), 40_000))
        assertNotNull(ContinueWatching.encode(video(more = ""","sid":1,"epid":2"""), 40_000))
        assertNull(ContinueWatching.encode(video(more = ""","sid":1"""), 40_000))
        assertNull(ContinueWatching.decode(null))
        assertNull(ContinueWatching.decode("{"))
        assertNull(ContinueWatching.decode("""{"aid":1,"cid":2,"bvid":"","title":"t"}"""))
        val bad = """{"aid":1,"cid":2,"bvid":"BV1","title":"t","progress":3}"""
        assertNull(ContinueWatching.decode(bad))
        val early = json<VideoModel>(
            """{"aid":1,"bvid":"BV17x411w7KC","cid":1,"title":"t","pub_time":4}"""
        )
        assertEquals(4L, ContinueWatching.decode(ContinueWatching.encode(early, 1))?.pubdate)
    }
}
