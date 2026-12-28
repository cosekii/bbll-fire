package com.xx.blbl.playback

import androidx.core.content.edit
import com.xx.blbl.AppController
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val KEY = "mediaHosts"
private const val TIMEOUT_MS = 5000

/**
 * Connects to the media servers of the last video while Bilibili is asked for the next one. From
 * overseas a new connection takes three round trips, and the addresses take about as long.
 */
internal object MediaHosts {
    private val preferences get() = AppController.instance().getSharedPreferences("BLBL", 0)

    /** The picture and the sound start at the first two. Addresses are signed: keep only hosts. */
    fun remember(urls: List<String>) {
        val hosts = urls.map { it.split('/').take(3).joinToString("/") }.distinct().take(2)
        val kept = hosts.joinToString(" ")
        if (kept != preferences.getString(KEY, "")) preferences.edit { putString(KEY, kept) }
    }

    /** The HTTP client of the player keeps these connections and uses them. */
    fun connect() = preferences.getString(KEY, "").orEmpty().split(' ').filter { it.isNotEmpty() }
        .forEach { host -> thread(isDaemon = true, name = "bbll-connect") { touch(host) } }

    private fun touch(host: String) {
        try {
            val connection = URL("$host/").openConnection() as HttpURLConnection
            connection.requestMethod = "HEAD"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.responseCode
        } catch (_: Exception) {
            // Old systems throw more than IOException. The player connects for itself and reports.
        }
    }
}
