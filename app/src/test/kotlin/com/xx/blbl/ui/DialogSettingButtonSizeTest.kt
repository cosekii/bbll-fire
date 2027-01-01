package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.xx.blbl.R
import com.xx.blbl.ui.settings.TvSettingsDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** dialog_setting.xml's close button uses the same px30 body size as tv_alert.xml without clipping. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogSettingButtonSizeTest : ScreenTest() {
    @Test
    fun closeButtonIs30pxSingleLineAndFitsInBothStates() {
        val dialog = TvSettingsDialog(activity, "播放完成后")
        dialog.choose(listOf("什么都不做", "播下一集或下一个分 P"), 0, "提示", {})
        idle()
        val close = checkNotNull(dialog.findViewById<TextView>(R.id.button_close))
        val label = close.text.toString()
        assertEquals("返回", label)
        assertEquals(Gravity.CENTER, close.gravity and Gravity.CENTER)

        val width = activity.resources.getDimensionPixelSize(R.dimen.px880)
        val height = activity.resources.getDimensionPixelSize(R.dimen.px82)
        close.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        close.layout(0, 0, close.measuredWidth, close.measuredHeight)

        val expected = activity.resources.getDimension(R.dimen.px30)
        val errors = mutableListOf<String>()
        for ((state, stateSet) in listOf(
            "normal" to intArrayOf(),
            "focused" to intArrayOf(android.R.attr.state_focused)
        )) {
            if (kotlin.math.abs(close.textSize - expected) > 0.01f) {
                errors.add("$state textSize expected:<$expected> but was:<${close.textSize}>")
            }
            if (close.lineCount != 1) errors.add("$state lineCount=${close.lineCount}")
            val avail = close.width - close.paddingLeft - close.paddingRight
            val textW = close.paint.measureText(label)
            if (textW > avail + 0.5f) errors.add("$state textW=$textW > avail=$avail")
            val ink = inkBox(close, label, stateSet)
            if (ink == null) {
                errors.add("$state no ink")
            } else {
                val (x0, y0, x1, y1) = ink
                if (x0 < 8 || x1 >= close.width - 8 || y0 < 2 || y1 >= close.height - 2) {
                    errors.add(
                        "$state ink [${ink.joinToString(",")}] touches edge of ${close.width}x${close.height}"
                    )
                }
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
        dialog.dismiss()
    }

    @Test
    fun sayMessageBodyUsesPx30BodySize() {
        val dialog = TvSettingsDialog(activity, "检查更新")
        dialog.say("当前版本：0.3.34")
        idle()
        val message = checkNotNull(dialog.findViewById<TextView>(R.id.textView))
        val expected = dialog.context.resources.getDimension(R.dimen.px30)
        assertEquals(
            "say body text must be px30 (U1 body >=29px)",
            expected,
            message.textSize,
            0.01f
        )
        dialog.dismiss()
    }

    @Test
    fun sayDefaultButtonUsesChineseConfirmLabel() {
        val dialog = TvSettingsDialog(activity, "检查更新")
        dialog.say("当前版本：0.3.34")
        idle()
        val close = checkNotNull(dialog.findViewById<TextView>(R.id.button_close))
        assertEquals(
            "say default button label must be Chinese confirm",
            activity.getString(R.string.confirm),
            close.text.toString()
        )
        dialog.dismiss()
    }

    private fun inkBox(view: TextView, label: String, stateSet: IntArray): IntArray? {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgDrawable =
            checkNotNull(AppCompatResources.getDrawable(view.context, R.drawable.tv_setting_row))
        bgDrawable.state = stateSet
        bgDrawable.setBounds(0, 0, bmp.width, bmp.height)
        bgDrawable.draw(canvas)
        val bg = bmp.getPixel(bmp.width / 2, 2)
        val paint = Paint(view.paint)
        paint.color = view.textColors.getColorForState(stateSet, Color.WHITE)
        val fm = paint.fontMetrics
        val y = (bmp.height - (fm.bottom - fm.top)) / 2 - fm.top
        val x = (bmp.width - paint.measureText(label)) / 2
        canvas.drawText(label, x, y, paint)

        var x0 = bmp.width
        var y0 = bmp.height
        var x1 = -1
        var y1 = -1
        for (py in 0 until bmp.height) {
            for (px in 0 until bmp.width) {
                val c = bmp.getPixel(px, py)
                val diff = kotlin.math.abs(Color.red(c) - Color.red(bg)) +
                    kotlin.math.abs(Color.green(c) - Color.green(bg)) +
                    kotlin.math.abs(Color.blue(c) - Color.blue(bg))
                if (Color.alpha(c) > 128 && diff > 120) {
                    if (px < x0) x0 = px
                    if (py < y0) y0 = py
                    if (px > x1) x1 = px
                    if (py > y1) y1 = py
                }
            }
        }
        return if (x1 >= x0) intArrayOf(x0, y0, x1, y1) else null
    }
}
