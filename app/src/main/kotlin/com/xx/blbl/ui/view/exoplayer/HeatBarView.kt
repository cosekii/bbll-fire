package com.xx.blbl.ui.view.exoplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.platform.PublicHttp
import java.io.IOException
import java.util.regex.Pattern

private const val BUCKETS = 100
private const val MIN_COMMENTS = 50
private val COMMENT = Pattern.compile("""<d p="([0-9.]+),""")

/**
 * Danmaku density over the time bar. Bilibili's own curve (bvc.bilivideo.com/pbp/data) answers 404
 * since at least December 2026.
 */
class HeatBarView(context: Context, attributes: AttributeSet) : View(context, attributes) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73FFFFFF }
    private val path = Path()

    /** Heights from 0 to 1. Null hides the curve. */
    var levels: FloatArray? = null
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val levels = levels ?: return
        val left = paddingLeft.toFloat()
        val right = (width - paddingRight).toFloat()
        val bottom = height.toFloat()
        val step = (right - left) / (levels.size - 1)
        path.rewind()
        path.moveTo(left, bottom)
        levels.forEachIndexed { i, level -> path.lineTo(left + i * step, bottom * (1 - level)) }
        path.lineTo(right, bottom)
        path.close()
        canvas.drawPath(path, paint)
    }

    companion object {
        /** Seconds of every comment in the public pool, from the network. Null without them. */
        @JvmStatic
        fun load(cid: Long): FloatArray? = try {
            times(PublicHttp.get("https://api.bilibili.com/x/v1/dm/list.so?oid=$cid"))
        } catch (error: IOException) {
            PlaybackLog.print("heat bar unavailable: $error")
            null
        }

        @JvmStatic
        fun times(xml: String): FloatArray {
            // Regex.findAll makes a matcher for every match, and each one copies the text.
            val found = COMMENT.matcher(xml)
            return buildList {
                while (found.find()) add(checkNotNull(found.group(1)).toFloat())
            }.toFloatArray()
        }

        /** Smoothed density, or null when there are too few comments to say anything. */
        @JvmStatic
        fun levels(seconds: FloatArray?, durationMs: Long): FloatArray? {
            if (seconds == null || seconds.size < MIN_COMMENTS || durationMs <= 0) return null
            val counts = FloatArray(BUCKETS)
            for (second in seconds) {
                val bucket = (second * 1000 * BUCKETS / durationMs).toInt()
                if (bucket in counts.indices) counts[bucket]++
            }
            val smooth = FloatArray(BUCKETS) {
                counts[maxOf(0, it - 1)] + 2 * counts[it] + counts[minOf(BUCKETS - 1, it + 1)]
            }
            val top = smooth.max()
            return if (top == 0f) null else FloatArray(BUCKETS) { smooth[it] / top }
        }
    }
}
