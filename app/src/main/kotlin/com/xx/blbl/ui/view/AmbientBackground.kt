package com.xx.blbl.ui.view

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.TransitionDrawable
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import com.xx.blbl.R
import com.xx.blbl.platform.Look

private const val WIDTH = 160
private const val HEIGHT = 90
private const val RADIUS = 14
private const val SETTLE_MS = 350L
private const val FADE_MS = 400
private const val SCALE = 6

/** Brightness left of the cover for 标准, 高 and 低; the text on it stays readable. */
private val LEVELS = floatArrayOf(.34f, .5f, .2f)

/** The page background: the focused card's cover, blurred and darkened. */
class AmbientBackground(private val target: ImageView) :
    ViewTreeObserver.OnGlobalFocusChangeListener {
    private var cover: ImageView? = null
    private var shown: Drawable =
        if (Look.background < LEVELS.size) untilFirstCover() else 0.toDrawable()
    private var latest = 0
    private val update = Runnable { update() }

    init {
        target.background = null
        target.scaleType = ImageView.ScaleType.FIT_XY
        target.setImageDrawable(shown)
    }

    override fun onGlobalFocusChanged(old: View?, focused: View?) {
        if (focused?.findViewById<View>(R.id.cover) == null) return
        cover = focused.findViewById(R.id.imageView)
        target.removeCallbacks(update)
        target.postDelayed(update, SETTLE_MS)
    }

    private fun update() {
        val from = cover?.takeIf { it.isShown }
        cover = null
        val level = LEVELS.getOrNull(Look.background) ?: return
        val picture = (from?.drawable as? BitmapDrawable)?.bitmap ?: return
        if (picture.isRecycled) return
        val request = ++latest
        blurWorker.post {
            val pixels = shrink(picture) ?: return@post
            blur(pixels, WIDTH, HEIGHT, RADIUS)
            val blurred = enlarge(pixels, WIDTH, HEIGHT, level)
            target.post { if (request == latest) show(blurred) }
        }
    }

    /** Null when Glide took the picture back meanwhile; the next focus change tries again. */
    private fun shrink(picture: Bitmap): IntArray? = try {
        // Glide may hand out a hardware bitmap, whose pixels only a copy can read.
        picture.copy(Bitmap.Config.ARGB_8888, false)?.let { readable ->
            val pixels = IntArray(WIDTH * HEIGHT)
            val small = readable.scale(WIDTH, HEIGHT)
            small.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
            small.recycle()
            readable.recycle()
            pixels
        }
    } catch (_: IllegalStateException) {
        null
    }

    private fun show(blurred: Bitmap) {
        val next = blurred.toDrawable(target.resources)
        if (Look.reduceMotion) {
            target.setImageDrawable(next)
        } else {
            val fade = TransitionDrawable(arrayOf(shown, next))
            target.setImageDrawable(fade)
            fade.startTransition(FADE_MS)
            // A finished transition still draws the old picture under the new one in every frame.
            target.postDelayed(
                { if (shown === next) target.setImageDrawable(next) },
                FADE_MS.toLong()
            )
        }
        shown = next
    }

    /** A picture of the gradient: drawing it itself takes the TV's GPU 10 ms a frame. */
    private fun untilFirstCover(): Drawable {
        val picture = createBitmap(WIDTH * SCALE, HEIGHT * SCALE)
        ContextCompat.getDrawable(target.context, R.drawable.tv_ambient)?.run {
            setBounds(0, 0, picture.width, picture.height)
            draw(Canvas(picture))
        }
        return picture.toDrawable(target.resources)
    }

    companion object {
        /**
         * Six times larger and darkened. A dark blur in 8 bits shows bands unless the rounding is
         * random.
         */
        internal fun enlarge(pixels: IntArray, width: Int, height: Int, level: Float): Bitmap {
            val w = width * SCALE
            val h = height * SCALE
            val out = IntArray(w * h)
            var noise = 1
            for (y in 0 until h) {
                val fromY = minOf(y.toFloat() / SCALE, height - 1f)
                val top = fromY.toInt() * width
                val bottom = minOf(fromY.toInt() + 1, height - 1) * width
                val fy = fromY - fromY.toInt()
                for (x in 0 until w) {
                    val fromX = minOf(x.toFloat() / SCALE, width - 1f)
                    val left = fromX.toInt()
                    val right = minOf(left + 1, width - 1)
                    val fx = fromX - left
                    val a = pixels[top + left]
                    val b = pixels[top + right]
                    val c = pixels[bottom + left]
                    val d = pixels[bottom + right]
                    noise = noise xor (noise shl 13)
                    noise = noise xor (noise ushr 17)
                    noise = noise xor (noise shl 5)
                    val round = (noise and 1023) / 1024f
                    var color = 0xFF
                    for (shift in 16 downTo 0 step 8) {
                        val upper = channel(a, shift) * (1 - fx) + channel(b, shift) * fx
                        val lower = channel(c, shift) * (1 - fx) + channel(d, shift) * fx
                        val mixed = (upper * (1 - fy) + lower * fy) * level + round
                        color = (color shl 8) or minOf(255, mixed.toInt())
                    }
                    out[y * w + x] = color
                }
            }
            return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        }

        private fun channel(color: Int, shift: Int) = (color shr shift) and 255

        /** Three box passes each way look like a Gaussian; edges repeat. */
        internal fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
            val line = IntArray(maxOf(width, height))
            repeat(3) {
                for (y in 0 until height) boxLine(pixels, y * width, 1, width, radius, line)
                for (x in 0 until width) boxLine(pixels, x, width, height, radius, line)
            }
        }

        private fun boxLine(
            pixels: IntArray,
            start: Int,
            step: Int,
            length: Int,
            radius: Int,
            line: IntArray
        ) {
            for (i in 0 until length) line[i] = pixels[start + i * step]
            val size = 2 * radius + 1
            var red = 0
            var green = 0
            var blue = 0
            for (i in -radius..radius) {
                val pixel = line[i.coerceIn(0, length - 1)]
                red += channel(pixel, 16)
                green += channel(pixel, 8)
                blue += channel(pixel, 0)
            }
            for (i in 0 until length) {
                pixels[start + i * step] = (0xFF shl 24) or
                    (red / size shl 16) or (green / size shl 8) or (blue / size)
                val into = line[minOf(i + radius + 1, length - 1)]
                val out = line[maxOf(i - radius, 0)]
                red += channel(into, 16) - channel(out, 16)
                green += channel(into, 8) - channel(out, 8)
                blue += channel(into, 0) - channel(out, 0)
            }
        }
    }
}
