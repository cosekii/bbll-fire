package com.xx.blbl.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withClip
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.platform.Look

private const val LENGTH = 72
private const val BOTTOM_LENGTH = 40

/**
 * Rows that scroll out at the top fade instead of being cut. The fading edge of View starts below
 * the padding, where the rows of a list with clipToPadding=false have already passed.
 */
class FadingRecyclerView(context: Context, attributes: AttributeSet?) :
    RecyclerView(context, attributes) {
    private val gradient =
        LinearGradient(0f, 0f, 0f, 1f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    private val erase = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = gradient
    }
    private val size = Matrix()

    /** The part being drawn. */
    private var drawnFrom = Int.MIN_VALUE
    private var drawnTo = Int.MAX_VALUE

    /** Fades a row cut off at the bottom too, where another row continues below the screen. */
    var fadeBottom = false

    override fun dispatchDraw(canvas: Canvas) {
        val top = fadeLength()
        val bottom = if (fadeBottom) bottomFadeLength() else 0
        if (top == 0 && bottom == 0) {
            super.dispatchDraw(canvas)
            return
        }
        val right = width.toFloat()
        val h = height.toFloat()
        val edge = if (bottom > 0) height - bottom else height
        canvas.withClip(0, top, width, edge) {
            drawnFrom = top
            drawnTo = edge
            super.dispatchDraw(canvas)
            drawnFrom = Int.MIN_VALUE
            drawnTo = Int.MAX_VALUE
        }
        // Only a cut strip needs a layer of its own.
        if (top > 0) {
            val strip = top.toFloat()
            val save = canvas.saveLayer(0f, 0f, right, strip, null)
            drawnTo = top
            super.dispatchDraw(canvas)
            drawnTo = Int.MAX_VALUE
            size.setScale(1f, strip)
            gradient.setLocalMatrix(size)
            canvas.drawRect(0f, 0f, right, strip, erase)
            canvas.restoreToCount(save)
        }
        if (bottom > 0) {
            val topEdge = edge.toFloat()
            val save = canvas.saveLayer(0f, topEdge, right, h, null)
            drawnFrom = edge
            super.dispatchDraw(canvas)
            drawnFrom = Int.MIN_VALUE
            size.setScale(1f, -bottom.toFloat())
            size.postTranslate(0f, h)
            gradient.setLocalMatrix(size)
            canvas.drawRect(0f, topEdge, right, h, erase)
            canvas.restoreToCount(save)
        }
    }

    /** Leaves out rows outside that part, with room for a grown card and its shadow. */
    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        val room = Look.px(LENGTH)
        val outside =
            child.y + child.height + room <= drawnFrom || child.y - room >= drawnTo
        return !outside && super.drawChild(canvas, child, drawingTime)
    }

    /** Grows with the part that is cut off, and never reaches into the next row. */
    private fun fadeLength(): Int {
        val cut = children.firstOrNull { it.top < 0 && it.bottom > 0 } ?: return 0
        return minOf(Look.px(LENGTH), -cut.top, cut.bottom)
    }

    /** Never fades past the cut-off part, so a whole row on screen stays crisp. */
    private fun bottomFadeLength(): Int {
        val h = height
        val cut = children.lastOrNull { it.top < h && it.bottom > h } ?: return 0
        return minOf(Look.px(BOTTOM_LENGTH), h - cut.top, cut.bottom - h)
    }
}
