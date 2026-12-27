package com.xx.blbl.ui.view.exoplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.util.AttributeSet
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.content.withStyledAttributes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.R
import androidx.media3.ui.TimeBar
import com.xx.blbl.network.response.ChapterModel
import com.xx.blbl.platform.Look

/** Media3's time bar with round ends, as wide as the view; seeking stays Media3's. */
@OptIn(UnstableApi::class)
class RoundTimeBar(context: Context, attributes: AttributeSet) :
    DefaultTimeBar(context, attributes) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var playedColor = Color.WHITE
    private var buffered = 0L
    private var duration = 0L
    private var scrub = -1L

    /** Where the video is, whatever the knob shows. */
    internal var played = 0L
        private set

    /** How far one press on LEFT or RIGHT moves. */
    internal var stepMs = 10_000L

    /** In the order of the video. */
    internal var chapters: List<ChapterModel> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    init {
        context.withStyledAttributes(attributes, intArrayOf(R.attr.played_color)) {
            playedColor = getColor(0, Color.WHITE)
        }
        // The thicker bar and larger knob show the focus; the system would add a grey box.
        if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        addListener(object : TimeBar.OnScrubListener {
            override fun onScrubStart(bar: TimeBar, at: Long) {
                scrub = at
            }

            override fun onScrubMove(bar: TimeBar, at: Long) {
                scrub = at
            }

            override fun onScrubStop(bar: TimeBar, at: Long, canceled: Boolean) {
                scrub = -1
                if (!canceled) played = at
            }
        })
    }

    override fun setPosition(position: Long) {
        played = position
        super.setPosition(position)
    }

    override fun setBufferedPosition(position: Long) {
        buffered = position
        super.setBufferedPosition(position)
    }

    override fun setDuration(length: Long) {
        duration = length
        super.setDuration(length)
    }

    /** Media3 would move by a twentieth of the video: six minutes in a film. */
    override fun onKeyDown(key: Int, event: KeyEvent): Boolean {
        setKeyTimeIncrement(PlayerUiLogic.timeBarStep(event.repeatCount, duration, stepMs))
        return super.onKeyDown(key, event)
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, from: Rect?) {
        super.onFocusChanged(focused, direction, from)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val half = Look.px(if (isFocused) 12 else 8) / 2f
        val end = x(if (scrub >= 0) scrub else played)
        canvas.bar(width.toFloat(), half, 0x40FFFFFF)
        canvas.bar(x(buffered), half, 0x59FFFFFF)
        canvas.bar(end, half, playedColor)
        paint.color = 0xCC000000.toInt()
        for (chapter in chapters) {
            val start = x(chapter.from * 1000)
            if (start > 0) {
                canvas.drawRect(start - 2, height / 2f - half, start + 2, height / 2f + half, paint)
            }
        }
        val knob = Look.px(if (isFocused) 15 else 9).toFloat()
        paint.color = Color.WHITE
        canvas.drawCircle(maxOf(knob, minOf(end, width - knob)), height / 2f, knob, paint)
    }

    private fun Canvas.bar(end: Float, half: Float, color: Int) {
        if (end <= 0) return
        val middle = height / 2f
        paint.color = color
        drawRoundRect(0f, middle - half, maxOf(end, 2 * half), middle + half, half, half, paint)
    }

    internal fun chapterAt(at: Long) = chapters.lastOrNull { it.from * 1000 <= at }

    fun x(at: Long) = if (duration <= 0) 0f else width * (at / duration.toFloat()).coerceIn(0f, 1f)
}
