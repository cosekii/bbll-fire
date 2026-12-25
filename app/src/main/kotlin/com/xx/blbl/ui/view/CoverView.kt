package com.xx.blbl.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.withStyledAttributes
import androidx.core.view.children
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.TvMotion

/**
 * The picture of a card. Needs duplicateParentState: it grows while the card has focus. Grid
 * measurements never change. The tag "avatar" makes it round.
 */
class CoverView(context: Context, attributes: AttributeSet?) :
    ConstraintLayout(context, attributes) {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Look.px(10).toFloat()
    }
    private var focused = false
    private val isAvatar get() = tag == "avatar"

    /** The corners of the whole cover, also for a child that starts lower. */
    private val corners = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            if (isAvatar) {
                outline.setOval(0, 0, view.width, view.height)
                return
            }
            val top = if (view === this@CoverView) 0 else -view.top
            outline.setRoundRect(0, top, view.width, top + height, Look.radius.toFloat())
        }
    }

    init {
        context.withStyledAttributes(attrs = intArrayOf(R.attr.tvFocus)) {
            stroke.color = getColor(0, Color.WHITE)
        }
        outlineProvider = corners
    }

    /** Only what reaches the corners is clipped: clipping the texts and icons too cost 1 ms a frame. */
    override fun onFinishInflate() {
        super.onFinishInflate()
        for (child in children) {
            if (child is TextView || child.layoutParams.width > 0) continue
            child.outlineProvider = corners
            child.clipToOutline = true
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The list would cut the shadow off at the edges of the card.
        (parent.parent as? ViewGroup)?.clipChildren = false
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val now = android.R.attr.state_focused in drawableState
        if (now == focused) return
        focused = now
        val scale = if (focused && Look.focus != Look.OUTLINE) 1.08f else 1f
        val lift = if (focused && Look.focus == Look.SHADOW) Look.px(28).toFloat() else 0f
        val card = parent as ViewGroup
        card.translationZ = if (focused) 1f else 0f
        // The shadow falls on the page, not on the title.
        for (child in card.children) {
            if (child !== this) child.translationZ = if (lift > 0) lift + 1 else 0f
        }
        animate().cancel()
        animate().scaleX(scale).scaleY(scale).translationZ(lift)
            .setDuration(TvMotion.duration(300)).setInterpolator(TvMotion.SETTLE).start()
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!focused || Look.focus != Look.OUTLINE) return
        val radius = if (isAvatar) width / 2f else Look.radius.toFloat()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, stroke)
    }
}
