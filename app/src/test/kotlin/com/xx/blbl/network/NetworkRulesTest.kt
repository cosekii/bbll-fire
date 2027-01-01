package com.xx.blbl.network

import com.google.protobuf.CodedOutputStream
import com.xx.blbl.model.WbiImage
import com.xx.blbl.model.live.LivePlayUrlDataModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules for all requests: account, signature, refusals and special answers. */
class NetworkRulesTest {
    private val environment = TestEnvironment()
    private val manager = NetworkManager(environment)
    private val requests = mutableListOf<Request>()
    private val ok = """{"code":0}"""

    /** Gives one body per request, and the last one to all further requests. */
    private fun answer(vararg bodies: String) {
        val left = ArrayDeque(bodies.toList())
        answerBytes { (if (left.size > 1) left.removeFirst() else left.first()).toByteArray() }
    }

    private fun answerBytes(body: () -> ByteArray) = manager.answerWith {
        requests += it
        Response.Builder().request(it).protocol(Protocol.HTTP_1_1).code(200).message("m")
            .body(body().toResponseBody("application/json".toMediaType())).build()
    }

    private fun video(change: VideoModel.() -> Unit) = VideoModel().apply(change)

    private fun sent(request: Request) = Buffer().also { request.body?.writeTo(it) }.readUtf8()

    @Test
    fun asksForNothingOfAnAccountWithoutCookies() {
        environment.cookies = emptyList()
        answer(ok)
        val known = video { aid = 1 }
        val refusals = listOf(
            refusal { manager.cancelFollowSeries(1, it) },
            refusal { manager.followSeries(1, it) },
            refusal { manager.collection(1, true, "2", it) },
            refusal { manager.giveCoin(1, null, 1, it) },
            refusal { manager.like(1, null, 1, it) },
            refusal { manager.tripleAction(1, null, it) },
            refusal { manager.userRelationModify("1", 1, it) },
            refusal { manager.playHeartbeat(known, 0, 1, 0, 1, 0, it) },
            refusal { manager.signOut(it) },
            refusal { manager.postForm(arrayOf("x"), it) }
        )
        assertEquals(List(10) { "No cookies" }, refusals.map { it.message })
        assertTrue(requests.isEmpty())
    }

    @Test
    fun knowsWhichRequestsNeedTheToken() {
        environment.cookies = listOf(TestEnvironment.cookie("SESSDATA", "session"))
        answer(ok)
        assertEquals("No cookies", refusal { manager.postForm(arrayOf("x"), it) }.message)
        assertEquals("Missing bilibili csrf", refusal { manager.signOut(it) }.message)
        assertTrue(requests.isEmpty())
        ask { manager.like(1, null, 1, it) }
        assertEquals("aid=1&like=1&csrf=", sent(requests.last()))
        ask { manager.followSeries(1, it) }
        assertEquals("season_id=1&csrf=", sent(requests.last()))
        ask { manager.playHeartbeat(video { aid = 1 }, 0, 1, 0, 1, 0, it) }
        assertFalse(sent(requests.last()).contains("csrf"))
    }

    @Test
    fun usesTheNewestToken() {
        environment.cookies += TestEnvironment.cookie("bili_jct", "newer")
        answer(ok)
        ask { manager.tripleAction(1, null, it) }
        assertEquals("aid=1&csrf=newer", sent(requests.single()))
    }

    @Test
    fun reportsNoProgressOfAnUnknownVideo() {
        environment.cookies = emptyList()
        answer(ok)
        val refused = refusal { manager.playHeartbeat(video { bvid = "" }, 0, 1, 0, 1, 0, it) }
        assertEquals("Missing id", refused.message)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun reportsWhatIsKnownAboutAVideo() {
        answer(ok)
        val series = video {
            bvid = "BV1"
            sid = 3
        }
        ask { manager.playHeartbeat(series, 0, 5, 1, 9, 0, it) }
        assertEquals(
            "bvid=BV1&sid=3&played_time=5&realtime=5&start_ts=9&type=4" +
                "&refer_url=https%3A%2F%2Fwww.bilibili.com%2F&play_type=1&csrf=csrf",
            sent(requests.single())
        )
    }

    @Test
    fun findsTheNumberOfAFavoriteFirst() {
        answer(
            """{"code":0,"data":{"View":{"aid":7}}}""",
            """{"code":0,"data":{"favoured":true}}"""
        )
        assertEquals(true, ask { manager.hasCollection(null, "BV1", it) }?.data?.favoured)
        val urls = requests.map { it.url.encodedPath + "?" + it.url.encodedQuery }
        val expected =
            listOf("/x/web-interface/view/detail?bvid=BV1", "/x/v2/fav/video/favoured?aid=7")
        assertEquals(expected, urls)
    }

    @Test
    fun saysWhyAFavoriteIsUnknown() {
        val nothing = refusal { manager.hasCollection(0, "", it) }
        assertEquals("Missing video identifier", nothing.message)
        answer("""{"code":-404,"message":"gone"}""")
        val gone = refusal { manager.hasCollection(null, "BV1", it) } as ApiFailure
        assertEquals("gone" to -404, gone.message to gone.code)
        for (body in listOf(
            ok,
            """{"code":0,"data":{}}""",
            """{"code":0,"data":{"View":{"aid":0}}}"""
        )) {
            answer(body)
            val unknown = refusal { manager.hasCollection(0, "BV1", it) }
            assertEquals("Missing video aid", unknown.message)
        }
        manager.answerWith { throw IOException("offline") }
        assertEquals("offline", refusal { manager.hasCollection(null, "BV1", it) }.message)
    }

    private fun keys(image: String, sub: String) = WbiImage().apply {
        img_url = image
        sub_url = sub
    }

    @Test
    fun signsAQuery() {
        val key = "0123456789abcdef0123456789abcdef"
        answer(ok)
        manager.setWbiInfo(keys("https://i/bfs/wbi/$key.png", "https://i/bfs/wbi/$key.png"))
        // Keeps the keys that Bilibili leaves out.
        manager.setWbiInfo(keys("", ""))
        ask { manager.searchByTypeWbi(SearchType.Video, "!'()*a+b 你~", 1, "", 0, 7, 0, it) }
        val url = requests.single().url
        assertEquals("a+b 你~", url.queryParameter("keyword"))
        val now = System.currentTimeMillis() / 1000
        assertTrue(now - checkNotNull(url.queryParameter("wts")).toLong() in 0..20)
        val (begin, end) = listOf("begin", "end").map {
            checkNotNull(url.queryParameter("pubtime_${it}_s")).toLong()
        }
        assertTrue(now - end in 0..20)
        assertEquals("a week", 604800L, end - begin)
        val query = (url.queryParameterNames - "w_rid").sorted().joinToString("&") {
            val value = URLEncoder.encode(url.queryParameter(it), "UTF-8")
            it + "=" + value.replace("+", "%20").replace("%7E", "~")
        }
        val expected = MessageDigest.getInstance("MD5")
            .digest((query + "ef225870f2afa3d3bb5119a3dce7c69d").toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, url.queryParameter("w_rid"))
    }

    @Test
    fun sendsChosenZoneTid() {
        val key = "0123456789abcdef0123456789abcdef"
        answer(ok)
        manager.setWbiInfo(keys("https://i/bfs/wbi/$key.png", "https://i/bfs/wbi/$key.png"))
        manager.setWbiInfo(keys("", ""))
        ask { manager.searchByTypeWbi(SearchType.Video, "cats", 3, "totalrank", 0, 0, 211, it) }
        val url = requests.single().url
        assertEquals("211", url.queryParameter("tids"))
        assertEquals("3", url.queryParameter("page"))
        assertEquals("video", url.queryParameter("search_type"))
        val query = (url.queryParameterNames - "w_rid").sorted().joinToString("&") {
            val value = URLEncoder.encode(url.queryParameter(it), "UTF-8")
            it + "=" + value.replace("+", "%20").replace("%7E", "~")
        }
        val expected = MessageDigest.getInstance("MD5")
            .digest((query + "ef225870f2afa3d3bb5119a3dce7c69d").toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, url.queryParameter("w_rid"))
    }

    @Test
    fun asksUnsignedWithoutKeys() {
        answer(ok)
        ask { manager.getUserSpace("(4)", it) }
        val url = requests.single().url
        assertEquals("(4)", url.queryParameter("mid"))
        assertFalse(url.queryParameterNames.any { it == "wts" || it == "w_rid" })
    }

    @Test
    fun leavesOutWhatIsNotKnownOfAVideo() {
        answer(ok)

        fun parameters(request: () -> Unit): Map<String, String?> {
            request()
            val url = requests.last().url
            return url.queryParameterNames.associateWith(url::queryParameter)
        }
        val plain = parameters { ask { manager.getVideoPlayInfoWbi(null, null, 3, 80, 16, 0, it) } }
        assertEquals(setOf("cid", "qn", "fnver", "fnval", "fourk"), plain.keys - fixed)
        val episode = parameters {
            ask { manager.getVideoPlayPgcInfo(null, "", 4, null, 80, 16, 0, it) }
        }
        assertEquals("4", episode["ep_id"])
        assertTrue(listOf("avid", "bvid", "cid").none(episode::containsKey))
        assertEquals("https://www.bilibili.com/bangumi/play/ep4", requests.last().header("Referer"))
        val info = parameters { ask { manager.getPlayerInfoWbi(null, null, 3, it) } }
        assertEquals(mapOf("cid" to "3"), info)
        val parts = parameters { ask { manager.getVideoPv(5, "", it) } }
        assertEquals(mapOf("aid" to "5"), parts)
    }

    private val fixed = setOf("voice_balance", "gaia_source", "isGaiaAvoided")

    private fun episode(body: String): Base2Response<PlayInfoModel>? {
        answer(body)
        return ask<Base2Response<PlayInfoModel>> {
            manager.getVideoPlayPgcInfo(1, "BV1", 2, 3, 80, 16, 0, it)
        }
    }

    @Test
    fun readsTheStreamsOfAnEpisode() {
        val dash = """"dash":{"video":[{"base_url":"https://v"}]}"""
        val playable = episode("""{"code":0,"result":{"video_info":{"quality":80,$dash}}}""")
        assertEquals(VideoPlayResponse.PLAYABLE, VideoPlayResponse.classifyPgc(playable))
        assertEquals(80, playable?.result?.quality)
        val challenges = listOf(
            """{"code":0,"result":{"video_info":{"v_voucher":"v"}}}""",
            """{"code":0,"result":{"v_voucher":"v","video_info":{$dash}}}""",
            """{"code":0,"data":{"v_voucher":"v"}}"""
        )
        for (body in challenges) {
            val outcome = VideoPlayResponse.classifyPgc(episode(body))
            assertEquals(body, VideoPlayResponse.VERIFICATION_REQUIRED, outcome)
        }
    }

    private fun assertRefused(code: Int, message: String?, body: String) {
        val response = episode(body)
        assertEquals(code to message, response?.code to response?.message)
        assertEquals(VideoPlayResponse.FAILED, VideoPlayResponse.classifyPgc(response))
    }

    @Test
    fun understandsARefusedEpisode() {
        assertRefused(
            -10403,
            "not entitled",
            """{"code":0,"result":{"video_info":{"code":-10403,"message":"not entitled"}}}"""
        )
        assertRefused(
            -5,
            "success",
            """{"code":0,"message":"success","result":{"video_info":{"code":-5,"message":null}}}"""
        )
        val limited = """{"code":0,"result":{"play_check":{"limit_play_reason":"%s"}}}"""
        assertRefused(-10403, "抱歉，您所在地区不可观看", limited.format("AREA_LIMIT"))
        assertRefused(-10403, "哔哩哔哩限制播放：PAY", limited.format("PAY"))
        assertRefused(-404, "gone", """{"code":-404,"message":"gone","result":{}}""")
        val empty = listOf(
            """{"code":0,"result":{"play_check":{}}}""",
            """{"code":0,"result":{"play_check":{"limit_play_reason":null}}}""",
            """{"code":0,"result":{}}""",
            """{"code":0,"result":{"video_info":{"code":null}}}""",
            """{"code":0,"result":{"video_info":{"code":0}}}"""
        )
        for (body in empty) {
            val outcome = VideoPlayResponse.classifyPgc(episode(body))
            assertEquals(body, VideoPlayResponse.MISSING_STREAMS, outcome)
        }
        assertThrows(RuntimeException::class.java) {
            episode("""{"code":0,"result":{"video_info":{"code":"x"}}}""")
        }
        manager.answerWith { throw IOException("offline") }
        assertThrows(IOException::class.java) {
            ask<Base2Response<PlayInfoModel>> {
                manager.getVideoPlayPgcInfo(1, "BV1", 2, 3, 80, 16, 0, it)
            }
        }
    }

    private fun live(body: String): BaseResponse<LivePlayUrlDataModel>? {
        answer(body)
        return ask<BaseResponse<LivePlayUrlDataModel>> { manager.getLiveUrl(6, 10000, it) }
    }

    @Test
    fun saysWhenARoomGivesNoStream() {
        val empty = listOf(
            """{"code":0,"data":null}""",
            """{"code":0,"data":{"playurl_info":null}}""",
            """{"code":0,"data":{"playurl_info":{"playurl":{"stream":null}}}}"""
        )
        for (body in empty) {
            val response = live(body)
            assertEquals(body, -1 to "这个直播间没有给出直播流", response?.code to response?.message)
        }
        val refused = live("""{"code":60004,"message":"gone","data":null}""")
        assertEquals(60004 to "gone", refused?.code to refused?.message)
    }

    private fun outcome(body: String): VideoPlayResponse {
        answer(body)
        return VideoPlayResponse.classify(
            ask<BaseResponse<PlayInfoModel>> { manager.getVideoPlayInfo(1, "", 3, 80, 16, 0, it) }
        )
    }

    @Test
    fun tellsWhetherAVideoCanBePlayed() {
        fun data(text: String) = outcome("""{"code":0,"data":$text}""")
        assertEquals(VideoPlayResponse.FAILED, outcome("""{"code":-351}"""))
        assertEquals(VideoPlayResponse.FAILED, outcome("null"))
        assertEquals(VideoPlayResponse.FAILED, VideoPlayResponse.classifyPgc(null))
        val challenge = """{"code":-352,"data":{"v_voucher":"v","durl":[{"url":"https://v"}]}}"""
        assertEquals(VideoPlayResponse.VERIFICATION_REQUIRED, outcome(challenge))
        val playable = listOf(
            """{"dash":{"video":[null,{"base_url":""},{"base_url":"https://v"}]}}""",
            """{"dash":{"video":[]},"durl":[{"url":"https://v"}]}"""
        )
        for (text in playable) assertEquals(text, VideoPlayResponse.PLAYABLE, data(text))
        val missing = listOf(
            "null",
            "{}",
            """{"dash":{}}""",
            """{"durl":[]}""",
            """{"durl":[null]}""",
            """{"durl":[{}]}""",
            """{"durl":[{"url":"https://v"},{"url":" "}]}"""
        )
        for (text in missing) assertEquals(text, VideoPlayResponse.MISSING_STREAMS, data(text))
    }

    @Test
    fun namesTheFailureOfAnAnswer() {
        assertEquals(Int.MIN_VALUE, ApiFailure.fromResponse(null)?.code)
        assertNull(ApiFailure.fromResponse("text"))
        assertNull(ApiFailure.fromResponse(BaseResponse<Any>()))
        val refused = listOf(
            BaseResponse<Any>().apply {
                code = -1
                message = "m"
            },
            Base2Response<Any>().apply {
                code = -1
                message = "m"
            },
            BaseBaseResponse().apply {
                code = -1
                message = "m"
            }
        ).map(ApiFailure::fromResponse)
        assertEquals(List(3) { -1 to "m" }, refused.map { it?.code to it?.message })
    }

    @Test
    fun readsTheOldListOfDanmaku() {
        answer(
            """<?xml version="1.0" encoding="UTF-8"?><i><chatid>1</chatid>
            <d p="1.2345,1,25,16777215,0,0,user,1,0">a &amp; b</d>
            <d p="2.5,4,18,255,0,0,user,2,0">bottom</d><d p="3,5,30,1,0,0,user,3,0">top</d>
            <d p="4,6,30,1,0,0,user,3,0"/><d p="4,1,30">short</d></i>"""
        )
        val lines = ask { manager.getDm(123, it) }.orEmpty()
        val expected = listOf(
            listOf(1235L, "a & b", 1, 25, 16777215),
            listOf(2500L, "bottom", 4, 18, 255),
            listOf(3000L, "top", 5, 30, 1),
            listOf(4000L, "", 1, 30, 1)
        )
        val read = lines.map {
            listOf(it.positionMillis, it.content, it.mode, it.textSize, it.color)
        }
        assertEquals(expected, read)
        assertEquals("one number per line", 4, lines.map { it.id }.toSet().size)
        assertEquals("/x/v1/dm/list.so", requests.single().url.encodedPath)
        for (broken in listOf(
            "<i><d",
            """<i><d p="x,1,2,3,4,5,6,7,8">a</d></i>""",
            "<i><d>a</d></i>"
        )) {
            answer(broken)
            assertTrue(broken, refusal { manager.getDm(1, it) } is Exception)
        }
        manager.answerWith { throw IOException("offline") }
        assertEquals("offline", refusal { manager.getDm(1, it) }.message)
    }

    @Test
    fun leavesOutDanmakuMadeOfCode() {
        val lines = (1..9).joinToString("") { """<d p="1,$it,25,7,0,0,user,1,0">$it</d>""" }
        answer("<i>$lines</i>")
        val shown = listOf("1" to 1, "2" to 1, "3" to 1, "4" to 4, "5" to 5, "6" to 1)
        assertEquals(shown, ask { manager.getDm(1, it) }?.map { it.content to it.mode })
        val segment = (1..9).map { 1 to message(3 to it, 7 to "$it") }.toTypedArray()
        answerBytes { message(*segment) }
        val read = ask { manager.getVideoCommentWbi(11, 22, 3, it) }?.lines
        assertEquals(shown, read?.map { it.content to it.mode })
    }

    /** A protobuf message with [fields] under their numbers. */
    private fun message(vararg fields: Pair<Int, Any>): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        for ((number, value) in fields) {
            when (value) {
                is ByteArray -> output.writeByteArray(number, value)
                is String -> output.writeString(number, value)
                is Number -> output.writeInt64(number, value.toLong())
            }
        }
        output.flush()
        return bytes.toByteArray()
    }

    @Test
    fun readsASegmentOfDanmaku() {
        val line = message(
            1 to 5_000_000_000, 2 to 61_000, 3 to 5, 4 to 25, 5 to 0xffffff, 6 to "sender",
            7 to "你好", 8 to 1_700_000_000, 9 to 11, 12 to "5", 22 to "animation", 24 to 60001
        )
        val segment = message(1 to line, 2 to 1, 1 to message(3 to 6, 24 to 1), 5 to line)
        answerBytes { segment }
        val lines = ask { manager.getVideoCommentWbi(11, 22, 3, it) }?.lines.orEmpty()
        val shown = lines.map {
            listOf(it.id, it.positionMillis, it.content, it.mode, it.textSize, it.color)
        }
        val special = listOf<Any>(5_000_000_000, 61_000L, "你好", 5, 25, 0xffffff)
        assertEquals(listOf(special, listOf<Any>(0L, 0L, "", 1, 0, 0)), shown)
        assertEquals(listOf(11 to true, 0 to false), lines.map { it.weight to it.colorful })
        val url = "/x/v2/dm/web/seg.so" to listOf("11", "22", "3", "1")
        val asked = requests.single().url
        val query = listOf("oid", "pid", "segment_index", "type").map(asked::queryParameter)
        assertEquals(url, asked.encodedPath to query)
        answerBytes { segment.copyOf(segment.size - 1) }
        assertTrue(refusal { manager.getVideoCommentWbi(11, 22, 3, it) } is IOException)
    }

    @Test
    fun keepsTheCookiesAndTheIdentityOfTheApp() {
        manager.loadCookie()
        assertEquals(1, environment.reloads)
        assertEquals("agent", manager.currentUA)
        manager.refreshUA()
        assertEquals("new agent", manager.currentUA)
    }

    @Test
    fun connectsToTheLiveServerWithoutLoadingAnything() {
        answer("")
        manager.connectLive()
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (requests.isEmpty() && System.nanoTime() < until) Thread.sleep(5)
        val asked = requests.map { "${it.method} ${it.url}" }
        assertEquals(listOf("HEAD https://api.live.bilibili.com/"), asked)
    }

    @Test
    fun visitsTheMainPageForItsCookies() {
        answer("<html>")
        manager.getMainPage()
        manager.answerWith {
            requests += it
            throw IOException("offline")
        }
        manager.getMainPage()
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (requests.size < 2 && System.nanoTime() < until) Thread.sleep(5)
        assertEquals(List(2) { "https://www.bilibili.com/" }, requests.map { it.url.toString() })
    }
}
