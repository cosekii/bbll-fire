package com.xx.blbl.platform

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.FrameMetrics
import androidx.core.content.getSystemService
import androidx.fragment.app.FragmentActivity
import com.xx.blbl.network.PlaybackLog
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.FrameMetricsBuilder
import org.robolectric.shadows.ShadowActivityManager
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelemetryTest {
    private val app = RuntimeEnvironment.getApplication()
    private val file = File(app.cacheDir, "telemetry.log")
    private val system = Thread.getDefaultUncaughtExceptionHandler()

    @After
    fun stop() {
        PlaybackLog.keep = null
        Thread.setDefaultUncaughtExceptionHandler(system)
    }

    private fun start() {
        ShadowLog.setLoggable("BBLLTrace", Log.VERBOSE)
        Telemetry.start(app) { it.cacheDir }
    }

    private fun lines(): List<String> {
        Thread.getAllStackTraces().keys.filterIsInstance<HandlerThread>()
            .filter { it.name == "BBLLTrace" }.forEach { shadowOf(it.looper).idle() }
        return file.readLines().map { it.substringAfter(' ') }
    }

    @Test
    fun keepsNothingUnlessAsked() {
        Telemetry.start(app) { it.cacheDir }
        assertNull(PlaybackLog.keep)
        assertFalse(file.exists())
    }

    @Test
    fun keepsPlaybackAndHowTheAppEnded() {
        file.writeText("0 before\n")
        file.setLastModified(1)
        val manager = shadowOf(app.getSystemService<ActivityManager>())
        manager.addApplicationExitInfo(
            ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
                .setReason(ApplicationExitInfo.REASON_LOW_MEMORY).setTimestamp(9000).build()
        )
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
        start()
        PlaybackLog.print("state=ready")
        val secret = IllegalStateException("https://cdn/?mid=42", RuntimeException("42"))
        Thread.getDefaultUncaughtExceptionHandler()
            ?.uncaughtException(Thread.currentThread(), secret)
        val kept = lines()
        assertTrue(kept.toString(), kept.any { it.startsWith("app version=") })
        assertTrue(kept.toString(), kept.any { it.startsWith("exit reason=3 ") })
        assertTrue("state=ready" in kept)
        val crash = kept.single { it.startsWith("crash ") }
        assertTrue(crash, "IllegalStateException" in crash && " < java.lang.Runtime" in crash)
        assertFalse(crash, "42" in crash.replace(Regex(":\\d+"), ""))
    }

    @Test
    fun startsAnewWhenTheFileIsFull() {
        file.writeBytes(ByteArray(5_000_001))
        start()
        assertTrue(lines().single { it.startsWith("app ") }.isNotEmpty())
        assertEquals(5_000_001, File(file.path + ".old").length())
    }

    @Test
    fun sumsUpTheFramesOfAPage() {
        start()
        val screen = Robolectric.buildActivity(FragmentActivity::class.java).setup()
        for (ms in listOf(8L, 40L, 10L)) {
            val metrics = FrameMetricsBuilder()
                .setMetric(FrameMetrics.DRAW_DURATION, ms * 1_000_000).build()
            shadowOf(screen.get().window).reportOnFrameMetricsAvailable(metrics)
        }
        lines()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        val kept = lines()
        assertTrue(kept.toString(), "frames page= n=3 slow=1 p50=10.0 max=40.0" in kept)
        assertEquals(1, kept.count { it.startsWith("start ms=") })
        assertEquals(1, kept.count { it.startsWith("memory pss=") })
        screen.stop()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20))
        assertEquals(kept, lines())
    }
}
