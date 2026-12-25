package com.xx.blbl.platform

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.WebView
import com.bumptech.glide.Glide
import com.xx.blbl.AppController
import java.io.File
import java.util.concurrent.Executors

/** Measures and clears what the app keeps on disk. */
object CacheMaintenance {
    private val worker = Executors.newSingleThreadExecutor { work ->
        Thread(work, "bbll-cache-maintenance").apply { isDaemon = true }
    }

    @JvmStatic
    fun size(context: Context): Long =
        listOf(context.cacheDir, File(context.applicationInfo.dataDir, "app_webview"))
            .sumOf { folder -> folder.walkTopDown().filter { it.isFile }.sumOf { it.length() } }

    @JvmStatic
    fun enforceLimit(context: Context) {
        val app = context.applicationContext
        worker.execute {
            val megabytes = app.getSharedPreferences("BLBL", 0).getInt("cacheLimit", 0)
            if (megabytes > 0 && size(app) > megabytes.toLong() shl 20) clearNow(app, null)
        }
    }

    @JvmStatic
    fun clear(context: Context, completed: Runnable?) {
        val app = context.applicationContext
        worker.execute { clearNow(app, completed) }
    }

    private fun clearNow(app: Context, completed: Runnable?) {
        AppController.state().cache.clear()
        Glide.get(app).clearDiskCache()
        Handler(Looper.getMainLooper()).post {
            // The web view clears its own files, so the cookies and the account stay.
            var view: WebView? = null
            try {
                view = WebView(app)
                view.clearCache(true)
            } catch (failure: RuntimeException) {
                Log.w("BBLL", "Web cache provider unavailable", failure)
            } finally {
                view?.destroy()
                completed?.run()
            }
        }
    }
}
