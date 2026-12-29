@file:Suppress("DEPRECATION")

package com.xx.blbl.platform

import android.app.ActivityManager
import android.content.Context
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.Registry
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader
import com.bumptech.glide.load.engine.bitmap_recycle.LruBitmapPool
import com.bumptech.glide.load.engine.cache.LruResourceCache
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.module.GlideModule
import java.io.IOException
import java.io.InputStream
import kotlin.concurrent.thread
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** More than a screen of covers, which from overseas should not wait for each other. */
private const val COVERS_AT_ONCE = 32

/**
 * Limits the memory for images, and loads them together over one connection. Glide finds this
 * class through the manifest.
 */
class ImageCachePolicy : GlideModule {
    override fun applyOptions(context: Context, builder: GlideBuilder) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val low = manager.isLowRamDevice
        val cache = (manager.memoryClass / 12).coerceIn(4, if (low) 8 else 12)
        builder.setMemoryCache(LruResourceCache(cache.toLong() shl 20))
        builder.setBitmapPool(LruBitmapPool((if (low) 2L else 4L) shl 20))
    }

    override fun registerComponents(context: Context, glide: Glide, registry: Registry) {
        val loader = OkHttpUrlLoader.Factory(client)
        registry.replace(GlideUrl::class.java, InputStream::class.java, loader)
    }

    companion object {
        private val client by lazy {
            val together = Dispatcher().apply { maxRequestsPerHost = COVERS_AT_ONCE }
            OkHttpClient.Builder().dispatcher(together).build()
        }

        /** Tests have other ones. */
        internal var hosts = List(3) { "https://i$it.hdslb.com/" }

        /** Connects while Bilibili is asked for the first page, whose covers come right after. */
        fun connect() = thread(isDaemon = true, name = "bbll-images") {
            for (host in hosts) {
                val head = Request.Builder().url(host).head().build()
                client.newCall(head).enqueue(Connected)
            }
        }
    }

    /** Whatever the server said. A cover that does not load shows its own failure. */
    private object Connected : Callback {
        override fun onFailure(call: Call, e: IOException) = Unit

        override fun onResponse(call: Call, response: Response) = response.close()
    }
}
