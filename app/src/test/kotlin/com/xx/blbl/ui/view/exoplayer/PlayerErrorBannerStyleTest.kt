package com.xx.blbl.ui.view.exoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.xx.blbl.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** The playback error and reconnect banner (Media3's exo_error_message) on any screen. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerErrorBannerStyleTest : PlayerViewTest() {
    private fun banner(): TextView {
        val text = view.findViewById<TextView>(androidx.media3.ui.R.id.exo_error_message)
        view.setCustomErrorMessage("网络断开，正在重连…")
        idle(200)
        assertEquals(View.VISIBLE, text.visibility)
        return text
    }

    /** What the banner background composites to over a picture of [pictureColor]. */
    private fun backgroundOver(banner: TextView, pictureColor: Int): Int {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(pictureColor)
        val bg = checkNotNull(banner.background) { "error banner must have a backing" }
        bg.setBounds(0, 0, bmp.width, bmp.height)
        bg.draw(Canvas(bmp))
        return bmp.getPixel(32, 32)
    }

    @Test
    fun theErrorTextIsPx30WithItsOwnHeight() {
        val text = banner()
        val expected = text.resources.getDimension(R.dimen.px30)
        assertTrue("px30 resolved to $expected", expected >= 30f)
        assertEquals("banner text size must be px30, not Media3 sp", expected, text.textSize, 0.01f)
        assertEquals(
            "banner height must grow with its lines",
            ViewGroup.LayoutParams.WRAP_CONTENT,
            text.layoutParams.height
        )
    }

    @Test
    fun theBannerTextStaysReadableOverWhiteAndBlackPictures() {
        val text = banner()
        val onWhite =
            ColorUtils.calculateContrast(text.currentTextColor, backgroundOver(text, Color.WHITE))
        val onBlack =
            ColorUtils.calculateContrast(text.currentTextColor, backgroundOver(text, Color.BLACK))
        assertTrue("contrast over white picture too low: $onWhite", onWhite >= 4.5)
        assertTrue("contrast over black picture too low: $onBlack", onBlack >= 4.5)
    }

    @Test
    fun aLongErrorWrapsInsideScreenMarginsWithoutClipping() {
        val text = banner()
        view.setCustomErrorMessage(
            "播放失败了，网络连接中断，请检查路由器和电视的网络连接，" +
                "或者切换清晰度、切换解码方式、切换播放线路以后再试一次；" +
                "如果多次尝试仍然无法播放，请稍后再打开这个视频 (错误码 2003)"
        )
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 1920, 1080)
        val layout = checkNotNull(text.layout) { "no text layout" }
        val margins = text.layoutParams as ViewGroup.MarginLayoutParams
        assertTrue("left margin ${margins.leftMargin} too small", margins.leftMargin >= 80)
        assertTrue("right margin ${margins.rightMargin} too small", margins.rightMargin >= 80)
        assertTrue(
            "long error must wrap, lines=${text.lineCount}, width=${text.width}",
            text.lineCount >= 2
        )
        assertEquals(
            "last line must not be ellipsized",
            0,
            layout.getEllipsisCount(text.lineCount - 1)
        )
        val needed = layout.height + text.paddingTop + text.paddingBottom
        assertTrue(
            "height ${text.height} clips text block $needed (lines=${text.lineCount})",
            text.height >= needed - 2
        )
    }
}
