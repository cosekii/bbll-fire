package com.xx.blbl

import java.net.URL
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The fake server is called by download threads while the test thread reads its log. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FakeWebTest {
    @After
    fun cleanUp() = FakeWeb.serve()

    @Test
    fun recordsRequestsWhileTheTestThreadReadsThem() {
        val url = "https://fake-web.test/a"
        FakeWeb.serve(url to FakeWeb.Page(byteArrayOf(1)))
        val errors = ConcurrentLinkedQueue<Throwable>()
        val start = CountDownLatch(1)
        val threads = (0 until 4).map {
            thread(start = true) {
                start.await()
                repeat(300) {
                    try {
                        URL(url).openConnection().inputStream.use { input -> input.read() }
                    } catch (failure: Throwable) {
                        errors.add(failure)
                    }
                }
            }
        }
        start.countDown()
        while (threads.any { it.isAlive }) {
            try {
                FakeWeb.requests.map { it.url.toString() }.all { it == url }
            } catch (failure: Throwable) {
                errors.add(failure)
            }
        }
        threads.forEach { it.join(10_000) }
        val kinds = errors.map { "${it.javaClass.simpleName}: ${it.message}" }.distinct()
        assertTrue(kinds.toString(), errors.isEmpty())
        assertEquals(1200, FakeWeb.requests.size)
    }
}
