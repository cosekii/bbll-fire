package com.xx.blbl.platform

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

private const val MAX_BODY = 8 shl 20

/** GET for public data. Sends no cookie, so nothing here can carry the account. */
object PublicHttp {
    /** Blocks on the network. */
    @JvmStatic
    @Throws(IOException::class)
    fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            if (url.startsWith("https://api.bilibili.com/")) {
                connection.setRequestProperty("Referer", "https://www.bilibili.com/")
            }
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            // The danmaku server sends raw deflate whatever the client accepts.
            val body = connection.inputStream.let {
                val packed = connection.contentEncoding.equals("deflate", ignoreCase = true)
                if (packed) InflaterInputStream(it, Inflater(true)) else it
            }
            val text = ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (text.size() < MAX_BODY) {
                val count = body.read(buffer)
                if (count <= 0) break
                text.write(buffer, 0, count)
            }
            return text.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }
}
