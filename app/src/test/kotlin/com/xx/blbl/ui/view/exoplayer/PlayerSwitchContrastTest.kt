package com.xx.blbl.ui.view.exoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils.calculateContrast
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import kotlin.math.round
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Player settings switches against STANDARD U9: icon contrast at least 3:1. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSwitchContrastTest : PlayerViewTest() {
    private fun rounded(value: Double) = round(value * 100) / 100

    private fun switchRow(position: Int, value: String): View {
        var row = checkNotNull(list.findViewHolderForAdapterPosition(position)).itemView
        if (row.findViewById<TextView>(R.id.text_view_sub).text.toString() != value) {
            choose(position)
            row = checkNotNull(list.findViewHolderForAdapterPosition(position)).itemView
        }
        assertTrue(
            "switch row $position shows $value",
            row.findViewById<TextView>(R.id.text_view_sub).text == value
        )
        return row
    }

    /** Row and panel backgrounds drawn behind the toggle over a white or black picture. */
    private fun backdropBehind(row: View, backdrop: Int): Bitmap {
        val listWidth = list.width
        val listHeight = list.height
        val bmp = Bitmap.createBitmap(listWidth, listHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(backdrop)
        list.background?.let { bg ->
            bg.setBounds(0, 0, listWidth, listHeight)
            bg.draw(canvas)
        }
        val rect = Rect(0, 0, row.width, row.height)
        list.offsetDescendantRectToMyCoords(row, rect)
        row.background?.let { bg ->
            bg.state = row.drawableState
            bg.setBounds(rect)
            bg.draw(canvas)
        }
        return bmp
    }

    @Test
    fun switchesMeetIconContrastWhenFocusedAndUnfocusedOnWhiteAndBlackPictures() {
        play()
        view.showHideSettingView(true)
        idle(400)
        choose(7) // Danmaku settings page holds the three switches (rows 1, 6 and 7).
        val w = View.MeasureSpec.makeMeasureSpec(Look.px(1920), View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(Look.px(1080), View.MeasureSpec.EXACTLY)
        view.measure(w, h)
        view.layout(0, 0, Look.px(1920), Look.px(1080))
        idle(100)

        val failures = mutableListOf<String>()
        var minTrackVsBg = 99.0
        var minKnobVsTrack = 99.0
        var checks = 0
        for (position in listOf(1, 6, 7)) {
            for (value in listOf("开", "关")) {
                val on = value == "开"
                val row = switchRow(position, value)
                for (focused in listOf(false, true)) {
                    if (focused) row.requestFocus() else row.clearFocus()
                    idle(200)
                    assertTrue("row $position focus=$focused", row.isFocused == focused)
                    val toggle = row.findViewById<ImageView>(R.id.tv_setting_toggle)
                    val tw = toggle.width
                    val th = toggle.height
                    assertTrue("toggle laid out", tw > 0 && th > 0)
                    // px80x40 drawable: ON knob is x 46..74, OFF knob is x 6..34.
                    val knobX = if (on) tw * 60 / 80 else tw * 20 / 80
                    val trackX = if (on) tw * 30 / 80 else tw * 60 / 80
                    val toggleBmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                    val toggleCanvas = Canvas(toggleBmp)
                    toggle.drawable.setBounds(0, 0, tw, th)
                    toggle.drawable.draw(toggleCanvas)
                    val knobColor = toggleBmp.getPixel(knobX, th / 2)
                    val trackColor = toggleBmp.getPixel(trackX, th / 2)
                    toggleBmp.recycle()

                    val rect = Rect(0, 0, row.width, row.height)
                    list.offsetDescendantRectToMyCoords(row, rect)
                    val backdrops = listOf("white" to Color.WHITE, "black" to Color.BLACK)
                    for ((name, backdrop) in backdrops) {
                        val behind = backdropBehind(row, backdrop)
                        val bg = behind.getPixel(
                            (rect.left + toggle.left + trackX).coerceIn(0, behind.width - 1),
                            (rect.top + toggle.top + th / 2).coerceIn(0, behind.height - 1)
                        )
                        behind.recycle()
                        val trackVsBg = calculateContrast(trackColor, bg)
                        val knobVsTrack = calculateContrast(knobColor, trackColor)
                        checks++
                        minTrackVsBg = minOf(minTrackVsBg, trackVsBg)
                        minKnobVsTrack = minOf(minKnobVsTrack, knobVsTrack)
                        val label = "row=$position $value focused=$focused backdrop=$name " +
                            "track/bg=${rounded(trackVsBg)} knob/track=${rounded(knobVsTrack)}"
                        println("SWITCH-CONTRAST $label")
                        if (trackVsBg < 3.0 || knobVsTrack < 3.0) failures.add(label)
                    }
                }
            }
        }
        println(
            "SWITCH-CONTRAST SUMMARY checks=$checks minTrackVsBg=${rounded(minTrackVsBg)} " +
                "minKnobVsTrack=${rounded(minKnobVsTrack)} failures=${failures.size}"
        )
        assertTrue("U9 icon contrast < 3:1: $failures", failures.isEmpty())
    }
}
