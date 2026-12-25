package com.xx.blbl.cast

import android.util.Base64
import com.xx.blbl.FakeWeb
import com.xx.blbl.playback.AppTest
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Packs [json] as the phone app does. */
fun phoneExtension(json: String): String {
    val packed = ByteArrayOutputStream().also { out ->
        DeflaterOutputStream(out, Deflater(9, true)).use { it.write(json.toByteArray()) }
    }
    val key = "1pzhA828t4i.6Oq@".toByteArray()
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(key))
    val flags = Base64.URL_SAFE or Base64.NO_WRAP
    return Base64.encodeToString(cipher.doFinal(packed.toByteArray()), flags)
}

class CastRequestTest : AppTest() {
    private fun parse(json: String, title: String = "") =
        CastRequest.parse(phoneExtension(json), title)

    @Test
    fun readsThePhoneExtension() {
        val json = """{"aid":1,"cid":2,"bvid":"bv17x411w7KC","epId":3,"seasonId":4,"room_id":5,
            "progress":60,"page":3,"title":"inside","access_key":"secret"}"""
        val request = checkNotNull(parse(json))
        val expected = "aid=1 bvid=BV17x411w7KC cid=2 ep=3 season=4 room=5 part=2 start=60000ms"
        assertEquals(expected, request.toString())
        assertEquals("inside", request.title)
        assertEquals("given", parse(json, "given")?.title)
        assertFalse(request.resume || request.anyPart)
    }

    @Test
    fun findsTheExtensionInAnAddress() {
        val packed = phoneExtension("""{"aid":1}""")
        val forms = listOf(
            "http://v/1.mp4?a=b&_nva_ext_=$packed&c=d",
            "http://v/1.mp4?_nva_ext_=" + packed.replace("=", "%3D"),
            packed.replace("=", "%3d").replace('-', '+').replace('_', '/'),
            " $packed "
        )
        forms.forEach { assertEquals(1L, CastRequest.parse(it, "")?.aid) }
        val broken = listOf("", "&", "http://v/1.mp4", packed.drop(4), "~")
        broken.forEach { assertNull(CastRequest.parse(it, "")) }
    }

    @Test
    fun distrustsTheNumbers() {
        assertEquals("", parse("""{"aid":1,"bvid":"BV123"}""")?.bvid)
        assertNull(parse("""{"bvid":"BV123"}"""))
        assertNull(parse("""{"cid":2}"""))
        assertNull(parse("""{"aid":1,"x":"${"x".repeat(256 * 1024)}"}"""))
        assertEquals(864_000_000L, parse("""{"aid":1,"startPos":864000}""")?.startMs)
        assertEquals(864_001L, parse("""{"aid":1,"startPos":864001}""")?.startMs)
        assertEquals(0, parse("""{"aid":1,"page":0}""")?.part)
        assertEquals(6L, parse("""{"ep_id":0,"eid":6}""")?.episode)
    }

    @Test
    fun readsLinks() {
        val none = "aid=0 bvid= cid=0 ep=0 season=0 room=0 part=0 start=0ms"
        val links = mapOf(
            "https://www.bilibili.com/video/BV17x411w7KC?p=3&t=20" to
                none.replace("bvid=", "bvid=BV17x411w7KC").replace("part=0", "part=2")
                    .replace("start=0", "start=20000"),
            "看 bv17x411w7KC 吧" to none.replace("bvid=", "bvid=BV17x411w7KC"),
            "av170001" to none.replace("aid=0", "aid=170001"),
            "m.bilibili.com/bangumi/play/ep12" to none.replace("ep=0", "ep=12"),
            "https://www.bilibili.com/bangumi/play/ss34" to
                none.replace("season=0", "season=34"),
            "https://live.bilibili.com/h5/56?x=1" to none.replace("room=0", "room=56"),
            "【AV10】 https://www.bilibili.com/video/av20" to none.replace("aid=0", "aid=20")
        )
        links.forEach { (link, text) ->
            assertEquals(text, CastRequest.fromShare(link).toString())
        }
        assertNull(CastRequest.fromShare("AV1 编码是什么"))
        assertNull(CastRequest.fromShare("BV17x411w7KC9"))
    }

    @Test
    fun resumesWhenTheLinkNamesNoTime() {
        fun flags(link: String) = checkNotNull(CastRequest.fromShare(link))
            .let { it.resume to it.anyPart }
        assertEquals(true to true, flags("av20"))
        assertEquals(true to false, flags("https://www.bilibili.com/video/av20?p=1"))
        assertEquals(false to false, flags("https://www.bilibili.com/video/av20?t=1"))
    }

    @Test
    fun followsShortLinks() {
        fun to(address: String) = FakeWeb.Page(headers = mapOf("Location" to address))
        FakeWeb.serve(
            "https://b23.tv/a" to to("/b"),
            "https://b23.tv/b" to to("http://www.bilibili.com/video/av30"),
            "https://b23.tv/out" to to("https://evil.example/x"),
            "https://b23.tv/evil.example/" to FakeWeb.Page(),
            "https://b23.tv/loop" to to("https://b23.tv/loop"),
            "https://evil.example/x" to to("https://www.bilibili.com/video/av31")
        )
        assertEquals(30L, CastRequest.fromShare("http://b23.tv/a")?.aid)
        val first = FakeWeb.requests.first()
        assertFalse(first.instanceFollowRedirects)
        assertTrue(FakeWeb.requests.size == 2 && FakeWeb.requests.all { it.closed })
        assertEquals("Mozilla/5.0", first.getRequestProperty("User-Agent"))
        FakeWeb.requests.clear()
        assertNull(CastRequest.fromShare("https://b23.tv/out"))
        assertEquals(1, FakeWeb.requests.size)
        assertNull(CastRequest.fromShare("https://b23.tv/evil.example/"))
        assertNull(CastRequest.fromShare("https://b23.tv/gone"))
        FakeWeb.requests.clear()
        assertNull(CastRequest.fromShare("https://b23.tv/loop"))
        assertTrue(FakeWeb.requests.size <= 5)
    }

    @Test
    fun describesTheVideo() {
        val video = checkNotNull(
            parse("""{"aid":1,"cid":2,"bvid":"BV17x411w7KC","ep_id":3,"sid":4,"title":"t"}""")
        ).toVideo()
        val expected = listOf(1L, 2L, "BV17x411w7KC", 3L, 4L, "t")
        assertEquals(expected, video.run { listOf(aid, cid, bvid, epid, sid, title) })
        val room = checkNotNull(parse("""{"aid":1,"roomId":5,"title":"r"}""")).toVideo()
        val live = listOf(5L, 0L, "https://live.bilibili.com/5", "r")
        assertEquals(live, room.run { listOf(aid, cid, redirect_url, title) })
    }
}
