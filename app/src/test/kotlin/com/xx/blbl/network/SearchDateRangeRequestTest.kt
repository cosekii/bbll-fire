package com.xx.blbl.network

import com.xx.blbl.model.WbiImage
import com.xx.blbl.model.search.SearchType
import java.net.URLEncoder
import java.security.MessageDigest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The custom video publish date range is sent as begin/end epoch seconds and signed. */
class SearchDateRangeRequestTest {
    private val environment = TestEnvironment()
    private val manager = NetworkManager(environment)
    private val requests = mutableListOf<Request>()
    private val ok = """{"code":0,"data":{}}"""

    private fun answer() {
        manager.answerWith {
            requests += it
            Response.Builder().request(it).protocol(Protocol.HTTP_1_1).code(200).message("m")
                .body(ok.toByteArray().toResponseBody(null)).build()
        }
    }

    private fun signedWbi(image: String, sub: String) = WbiImage().apply {
        img_url = image
        sub_url = sub
    }

    private fun expectSigned(url: okhttp3.HttpUrl) {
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
    fun sendsExplicitBeginAndEndAndSignsThem() {
        answer()
        val key = "0123456789abcdef0123456789abcdef"
        manager.setWbiInfo(signedWbi("https://i/bfs/wbi/$key.png", "https://i/bfs/wbi/$key.png"))
        val begin = 1734393600L
        val end = 1735852799L
        ask {
            manager.searchByTypeWbi(SearchType.Video, "cats", 3, "click", 4, begin, end, 211, it)
        }
        val url = requests.single().url
        assertEquals("1734393600", url.queryParameter("pubtime_begin_s"))
        assertEquals("1735852799", url.queryParameter("pubtime_end_s"))
        assertEquals("211", url.queryParameter("tids"))
        assertEquals("3", url.queryParameter("page"))
        assertEquals("4", url.queryParameter("duration"))
        assertEquals("click", url.queryParameter("order"))
        assertEquals("video", url.queryParameter("search_type"))
        assertEquals("cats", url.queryParameter("keyword"))
        expectSigned(url)
    }

    @Test
    fun presetDaysKeepTheirRelativeWindow() {
        answer()
        ask { manager.searchByTypeWbi(SearchType.Video, "cats", 1, "totalrank", 0, 0, 0, it) }
        val all = requests.last().url
        assertEquals("0", all.queryParameter("pubtime_begin_s"))
        assertEquals("0", all.queryParameter("pubtime_end_s"))

        ask { manager.searchByTypeWbi(SearchType.Video, "cats", 1, "totalrank", 0, 7, 0, it) }
        val week = requests.last().url
        val now = System.currentTimeMillis() / 1000
        val end = checkNotNull(week.queryParameter("pubtime_end_s")).toLong()
        val begin = checkNotNull(week.queryParameter("pubtime_begin_s")).toLong()
        assertTrue(now - end in 0..20)
        assertEquals(604800L, end - begin)
    }
}
