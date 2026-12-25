package com.xx.blbl.cast

import android.util.Base64
import com.xx.blbl.model.video.VideoModel
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

private const val MAX_JSON = 256 * 1024
private val URLS = Regex("(?:https?://)?(?:[\\w-]+\\.)*(?:bilibili\\.com|b23\\.tv)/[^\\s\"'<>]+")
private val BVID = Regex("((?i:bv)1[0-9A-Za-z]{9})(?![0-9A-Za-z])")
private val LINK_PARTS = mapOf(
    "bvid" to BVID,
    "aid" to Regex("(?<![0-9A-Za-z])(?i:av)(\\d{2,})"),
    "ep_id" to Regex("/ep(\\d+)"),
    "season_id" to Regex("/ss(\\d+)"),
    "roomId" to Regex("live\\.bilibili\\.com/(?:h5/|blanc/)?(\\d+)"),
    "page" to Regex("[?&]p=(\\d{1,5})"),
    "startPos" to Regex("[?&]t=(\\d{1,6})")
)

/** What the Bilibili phone app asks a TV to play: ids, not a stream address. */
class CastRequest private constructor(json: JSONObject, title: String) {
    val aid = json.optLong("aid")
    val cid = json.optLong("cid")

    // Anyone on the LAN can send this, and a malformed number crashes the id conversion.
    val bvid = json.optString("bvid").let { if (BVID.matches(it)) "BV" + it.substring(2) else "" }
    val episode = json.first("eid", "ep_id", "epId")
    val season = json.first("sid", "season_id", "seasonId")
    val room = json.first("roomId", "room_id")

    // Phones send seconds or milliseconds; no video is ten days long.
    val startMs = json.first("startPos", "progress").let { if (it > 864_000) it else it * 1000 }

    /** Zero-based part of a multi-part video. */
    val part = (json.optInt("page") - 1).coerceAtLeast(0)
    var title: String = title.ifEmpty { json.optString("title") }

    /** The link names no time, so the account's last position counts. */
    var resume = false
        private set

    /** The link names neither a time nor a part. */
    var anyPart = false
        private set

    private val playable
        get() = aid > 0 || bvid.isNotEmpty() || episode > 0 || season > 0 || room > 0

    fun toVideo() = VideoModel().also {
        it.title = title
        if (room > 0) {
            it.aid = room
            it.redirect_url = "https://live.bilibili.com/$room"
        } else {
            it.aid = aid
            it.bvid = bvid
            it.cid = cid
            it.epid = episode
            it.sid = season
        }
    }

    override fun toString() = "aid=$aid bvid=$bvid cid=$cid ep=$episode season=$season" +
        " room=$room part=$part start=${startMs}ms"

    companion object {
        private fun JSONObject.first(vararg names: String) =
            names.map { optLong(it) }.firstOrNull { it > 0 } ?: 0

        /**
         * Reads the encrypted extension: base64url, AES-CBC, raw deflate, JSON. Returns null when
         * the text holds none. The JSON can carry the phone's own login, so never log it.
         */
        fun parse(text: String, title: String): CastRequest? {
            val payload = text.substringAfter("_nva_ext_=").substringBefore('&').trim()
                .replace("%3D", "=", ignoreCase = true).replace('+', '-').replace('/', '_')
            if (payload.isEmpty()) return null
            return try {
                val key = "1pzhA828t4i.6Oq@".toByteArray()
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(key))
                val packed = cipher.doFinal(Base64.decode(payload, Base64.URL_SAFE))
                CastRequest(JSONObject(inflate(packed)), title).takeIf { it.playable }
            } catch (notAnExtension: Exception) {
                null
            }
        }

        private fun inflate(packed: ByteArray): String {
            val inflater = Inflater(true)
            try {
                inflater.setInput(packed)
                val text = ByteArray(MAX_JSON + 1)
                val size = inflater.inflate(text)
                require(size <= MAX_JSON) { "too large" }
                return String(text, 0, size)
            } finally {
                inflater.end()
            }
        }

        /**
         * Finds the video in shared text: a page address, a b23.tv short link or a bare BV/av
         * number. Short links need the network. Returns null when there is no video.
         */
        fun fromShare(text: String): CastRequest? {
            // A title may look like a video number ("AV1 ..."), so addresses come first.
            val linked = URLS.findAll(text).firstNotNullOfOrNull { link ->
                generateSequence(link.value, ::redirect).take(5).firstNotNullOfOrNull(::fromLink)
            }
            return linked ?: fromLink(text)
        }

        private fun fromLink(link: String): CastRequest? {
            val json = JSONObject()
            for ((name, pattern) in LINK_PARTS) {
                pattern.find(link)?.let { json.put(name, it.groupValues[1]) }
            }
            val request = CastRequest(json, "")
            request.resume = !json.has("startPos")
            request.anyPart = request.resume && !json.has("page")
            return request.takeIf { it.playable }
        }

        /** Next address of a short link, only ever asking Bilibili's own hosts. */
        private fun redirect(link: String): String? {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://" + link.replaceFirst(Regex("^https?://"), ""))
                if (!Regex("(?:.+\\.)?(?:b23\\.tv|bilibili\\.com)").matches(url.host)) return null
                connection = url.openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                return connection.getHeaderField("Location")?.let { URL(url, it).toString() }
            } catch (unreachable: IOException) {
                return null
            } finally {
                connection?.disconnect()
            }
        }
    }
}
