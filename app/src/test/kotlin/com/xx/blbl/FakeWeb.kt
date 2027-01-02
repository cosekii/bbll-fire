package com.xx.blbl

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.util.concurrent.CopyOnWriteArrayList

/** Answers every https address of a test. Java accepts such a factory once per process. */
object FakeWeb {
    /** [hold] runs before the body is read. */
    class Page(
        val body: ByteArray = ByteArray(0),
        val headers: Map<String, String> = emptyMap(),
        val hold: () -> Unit = {}
    )

    class Request(url: URL, private val page: Page) : HttpURLConnection(url) {
        @Volatile var closed = false

        init {
            responseCode = HTTP_OK
        }

        override fun connect() = Unit

        override fun usingProxy() = false

        override fun disconnect() {
            closed = true
        }

        override fun getInputStream() = ByteArrayInputStream(page.body).also { page.hold() }

        override fun getHeaderField(name: String) = page.headers[name]

        override fun getContentEncoding() = page.headers["Content-Encoding"]
    }

    @Volatile private var pages = emptyMap<String, Page>()
    val requests = CopyOnWriteArrayList<Request>()

    private val handler = object : URLStreamHandler() {
        override fun openConnection(url: URL): URLConnection {
            val page = pages[url.toString()] ?: throw IOException("unreachable")
            return Request(url, page).also { requests += it }
        }
    }

    init {
        URL.setURLStreamHandlerFactory { handler.takeIf { _ -> it == "https" } }
    }

    fun serve(vararg answers: Pair<String, Page>) {
        pages = mapOf(*answers)
        requests.clear()
    }
}
