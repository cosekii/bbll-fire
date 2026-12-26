package com.xx.blbl.network

import okhttp3.Request
import okhttp3.Response

private val FIELDS =
    listOf("avid", "bvid", "cid", "ep_id", "room_id", "qn", "quality", "fnval", "fourk", "platform")

private val REQUESTS = setOf("playurl", "getRoomPlayInfo")

/** The log of playback. It names the cookies but never shows their values. */
object PlaybackLog {
    /** Where the log also goes. Loads and requests write from their own threads. */
    @Volatile var keep: ((String) -> Unit)? = null

    /** Android writes what goes to System.out into its log. */
    fun print(message: String) {
        println("BBLLDiag $message")
        keep?.invoke(message)
    }

    internal fun api(request: Request, response: Response) {
        val url = request.url
        if (url.pathSegments.last() !in REQUESTS) return
        val fields = FIELDS.mapNotNull { name ->
            url.queryParameter(name)?.let { "$name=$it " }
        }.joinToString("")
        val cookies = request.header("Cookie")?.split(";").orEmpty()
            .map { it.substringBefore('=').trim() }
        print(
            "api ${url.encodedPath} http=${response.code} ${fields}referer=" +
                "${request.header("Referer")} cookies=$cookies ua=${request.header("User-Agent")}"
        )
    }
}
