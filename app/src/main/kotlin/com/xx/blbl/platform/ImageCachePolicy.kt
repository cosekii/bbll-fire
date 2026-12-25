@file:Suppress("DEPRECATION")

package com.xx.blbl.platform

import android.app.ActivityManager
import android.content.Context
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.Registry
import com.bumptech.glide.load.engine.bitmap_recycle.LruBitmapPool
import com.bumptech.glide.load.engine.cache.LruResourceCache
import com.bumptech.glide.module.GlideModule

/** Limits the memory for images. Glide finds this class through the manifest. */
class ImageCachePolicy : GlideModule {
    override fun applyOptions(context: Context, builder: GlideBuilder) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val low = manager.isLowRamDevice
        val cache = (manager.memoryClass / 12).coerceIn(4, if (low) 8 else 12)
        builder.setMemoryCache(LruResourceCache(cache.toLong() shl 20))
        builder.setBitmapPool(LruBitmapPool((if (low) 2L else 4L) shl 20))
    }

    override fun registerComponents(context: Context, glide: Glide, registry: Registry) = Unit
}
