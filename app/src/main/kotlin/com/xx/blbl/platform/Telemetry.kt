package com.xx.blbl.platform

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import androidx.fragment.app.FragmentActivity
import com.xx.blbl.network.PlaybackLog
import java.io.File

private const val TAG = "BBLLTrace"
private const val MAX_BYTES = 5_000_000L
private const val FRAMES_EVERY_MS = 5_000L
private const val MEMORY_EVERY = 12
private const val SLOW_MS = 16.7

/**
 * Writes how the app performs to a file on the device. Off unless `tools/telemetry.py on` sets the
 * log level of BBLLTrace. Nothing is sent anywhere.
 */
class Telemetry private constructor(private val file: File) {
    private val worker = Handler(HandlerThread(TAG).apply { start() }.looper)

    private fun keep(line: String) {
        val now = System.currentTimeMillis()
        worker.post { write("$now $line") }
    }

    /** Also called while the app is crashing, when nothing may fail any more. */
    @Synchronized
    private fun write(line: String) {
        runCatching {
            if (file.length() > MAX_BYTES) file.renameTo(File(file.path + ".old"))
            file.appendText(line + "\n")
        }
    }

    private fun keepCrashes() {
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Without the messages: they can hold a signed address.
            val causes = generateSequence(error) { it.cause }.take(5).joinToString(" < ") {
                "${it.javaClass.name} at ${it.stackTrace.take(8).joinToString(" ")}"
            }
            write("${System.currentTimeMillis()} crash $causes")
            system?.uncaughtException(thread, error)
        }
    }

    /** Why the app ended since it last wrote: also what it cannot see itself, such as low memory. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun keepExits(app: Application, since: Long) {
        app.getSystemService<ActivityManager>()?.getHistoricalProcessExitReasons(null, 0, 0)
            ?.filter { it.timestamp >= since }
            ?.forEach { keep("exit reason=${it.reason} status=${it.status} pss=${it.pss}") }
    }

    @RequiresApi(Build.VERSION_CODES.N)
    private inner class Frames : Application.ActivityLifecycleCallbacks {
        private val main = Handler(Looper.getMainLooper())
        private val durations = mutableListOf<Double>()
        private var started = false
        private var rounds = 0
        private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            if (!started) {
                started = true
                val ms = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
                keep("start ms=$ms")
            }
            durations += metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6
        }

        private fun summarize(page: String) {
            if (durations.isNotEmpty()) {
                durations.sort()
                val slow = durations.count { it > SLOW_MS }
                val numbers = listOf(durations[durations.size / 2], durations.last())
                    .joinToString(" max=") { "%.1f".format(null, it) }
                keep("frames page=$page n=${durations.size} slow=$slow p50=$numbers")
                durations.clear()
            }
            if (rounds++ % MEMORY_EVERY == 0) keep("memory pss=${Debug.getPss()}")
        }

        override fun onActivityStarted(activity: Activity) {
            activity.window.addOnFrameMetricsAvailableListener(listener, worker)
            main.postDelayed(
                object : Runnable {
                    override fun run() {
                        val page = (activity as? FragmentActivity)?.supportFragmentManager
                            ?.fragments?.lastOrNull { it.isVisible }?.javaClass?.simpleName
                        worker.post { summarize(page.orEmpty()) }
                        main.postDelayed(this, FRAMES_EVERY_MS)
                    }
                },
                FRAMES_EVERY_MS
            )
        }

        override fun onActivityStopped(activity: Activity) {
            activity.window.removeOnFrameMetricsAvailableListener(listener)
            main.removeCallbacksAndMessages(null)
        }

        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    companion object {
        /** Fire OS lets adb read only this folder of an app. */
        @Suppress("DEPRECATION")
        private fun folder(app: Application) = app.externalMediaDirs.firstOrNull()

        fun start(app: Application, folder: (Application) -> File? = ::folder) {
            if (!Log.isLoggable(TAG, Log.VERBOSE)) return
            val file = File(folder(app) ?: return, "telemetry.log")
            val lastWrite = file.lastModified()
            val telemetry = Telemetry(file)
            val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName
            telemetry.keep("app version=$version model=${Build.MODEL} sdk=${Build.VERSION.SDK_INT}")
            telemetry.keepCrashes()
            PlaybackLog.keep = telemetry::keep
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && lastWrite > 0) {
                telemetry.keepExits(app, lastWrite)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                app.registerActivityLifecycleCallbacks(telemetry.Frames())
            }
        }
    }
}
