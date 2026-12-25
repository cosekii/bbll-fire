package com.xx.blbl.ui.view.exoplayer

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import androidx.core.graphics.withTranslation
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.ui.DanmakuDisplayer
import com.kuaishou.akdanmaku.utils.Size

/** Puts a comment of the uploader on a dark pill, after the uploader's icon. */
internal class UpIconRenderer(private val icon: Drawable) : PremiumDanmakuRenderer() {
    private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(102, 0, 0, 0) }
    private val aspect = icon.intrinsicWidth / icon.intrinsicHeight.toFloat()

    override fun measure(
        item: DanmakuItem,
        displayer: DanmakuDisplayer,
        config: DanmakuConfig
    ): Size {
        val text = super.measure(item, displayer, config)
        return Size(text.width + 60 + (text.height * aspect).toInt(), text.height + 24)
    }

    override fun draw(
        item: DanmakuItem,
        canvas: Canvas,
        displayer: DanmakuDisplayer,
        config: DanmakuConfig
    ) {
        val width = canvas.width.toFloat()
        val height = canvas.height
        canvas.drawRoundRect(
            0f,
            0f,
            width,
            height.toFloat(),
            height / 2f,
            height / 2f,
            background
        )
        val iconWidth = ((height - 24) * aspect).toInt()
        icon.setBounds(26, 12, 26 + iconWidth, height - 12)
        icon.draw(canvas)
        canvas.withTranslation(iconWidth + 34f, 12f) {
            super.draw(item, canvas, displayer, config)
        }
    }
}
