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

    override fun dispatchDraw(canvas: Canvas) {
        val length = fadeLength()
        if (length == 0) {
            super.dispatchDraw(canvas)
            return
        }
        canvas.withClip(0, length, width, height) {
            drawnFrom = length
            super.dispatchDraw(canvas)
            drawnFrom = Int.MIN_VALUE
        }
        // Only this strip needs a layer.
        val right = width.toFloat()
        val bottom = length.toFloat()
        val save = canvas.saveLayer(0f, 0f, right, bottom, null)
        drawnTo = length
        super.dispatchDraw(canvas)
        drawnTo = Int.MAX_VALUE
        size.setScale(1f, bottom)
        gradient.setLocalMatrix(size)
        canvas.drawRect(0f, 0f, right, bottom, erase)
        canvas.restoreToCount(save)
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
}
