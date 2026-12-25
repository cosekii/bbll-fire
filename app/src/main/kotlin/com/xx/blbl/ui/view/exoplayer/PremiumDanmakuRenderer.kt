package com.xx.blbl.ui.view.exoplayer

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.render.SimpleRenderer
import com.kuaishou.akdanmaku.ui.DanmakuDisplayer
import com.kuaishou.akdanmaku.utils.Size

private val PINK = Color.rgb(241, 83, 159)
private val BLUE = Color.rgb(52, 140, 205)

/** Gives a comment of rank one its outline from pink to blue. */
internal open class PremiumDanmakuRenderer : SimpleRenderer() {
    private val fill = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val outline = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = 3f
    }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    /**
     * Widths go up in steps of 32 px. The GPU cache reuses a texture only for the same size, and on
     * a 4K TV it may keep about 400 MB of odd sizes, more than the system lets the app use.
     */
    override fun measure(
        item: DanmakuItem,
        displayer: DanmakuDisplayer,
        config: DanmakuConfig
    ): Size {
        val size = super.measure(item, displayer, config)
        return Size((size.width + 31) / 32 * 32, size.height)
    }

    override fun draw(
        item: DanmakuItem,
        canvas: Canvas,
        displayer: DanmakuDisplayer,
        config: DanmakuConfig
    ) {
        val data = item.data
        if (data.rank != 1) return super.draw(item, canvas, displayer, config)
        val size = data.textSize.coerceIn(12, 25)
        fill.textSize = size * (displayer.density - .6f) * config.textSizeScale
        fill.color = Color.BLACK or data.textColor
        fill.typeface = if (config.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        outline.textSize = fill.textSize
        outline.typeface = fill.typeface
        val width = fill.measureText(data.content)
        outline.shader = LinearGradient(0f, 0f, width, 0f, PINK, BLUE, Shader.TileMode.CLAMP)
        val baseline = 3f - fill.ascent()
        canvas.drawText(data.content, 3f, baseline, outline)
        canvas.drawText(data.content, 3f, baseline, fill)
        if (data.danmakuStyle == DanmakuItemData.DANMAKU_STYLE_SELF_SEND) {
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), border)
        }
    }
}
