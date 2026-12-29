package com.xx.blbl.platform

import com.bumptech.glide.Glide
import com.xx.blbl.AppController
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.MainActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Robolectric

private const val SCREEN = 12

class ImageCachePolicyTest : AppTest() {
    /** The covers follow the first list at once, and a new connection takes three round trips. */
    @Test
    fun connectsWhenTheAppOpens() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(404))
        ImageCachePolicy.hosts = listOf("${server.url("/")}")
        try {
            Robolectric.buildActivity(MainActivity::class.java).create().destroy()
            assertEquals("HEAD", server.takeRequest(5, TimeUnit.SECONDS)?.method)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun asksForAScreenOfCoversAtOnce() {
        val asked = CountDownLatch(SCREEN)
        val answer = CountDownLatch(1)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked.countDown()
                answer.await(10, TimeUnit.SECONDS)
                return MockResponse().setResponseCode(404)
            }
        }
        val glide = Glide.with(AppController.instance())
        val covers = List(SCREEN) { glide.downloadOnly().load("${server.url("/")}$it").submit() }
        try {
            asked.await(5, TimeUnit.SECONDS)
            assertEquals("covers that wait", 0, asked.count)
        } finally {
            answer.countDown()
            covers.forEach { it.cancel(true) }
            server.shutdown()
        }
    }
}
