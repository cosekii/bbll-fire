package com.xx.blbl.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.xx.blbl.R
import com.xx.blbl.model.series.BadgeInfoModel
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.card.showBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic

/** Binding the same corner badge again must not parse its colour or re-tint its background. */
class BadgeBindingTest : AppTest() {
    private class BadgeView(context: Context) : AppCompatTextView(context) {
        var tintSets = 0
            private set

        init {
            setTextColor(Color.WHITE)
            background = ContextCompat.getDrawable(context, R.drawable.badge_background)
        }

        override fun setBackgroundTintList(tint: ColorStateList?) {
            tintSets++
            super.setBackgroundTintList(tint)
        }
    }

    private fun badge(color: String?) = BadgeInfoModel().apply {
        text = "会员"
        bg_color_night = color
    }

    @Test
    fun repeatedBindsDoNotComputeOrSetTheTintAgain() {
        mockStatic(ColorUtils::class.java, Mockito.CALLS_REAL_METHODS).use { contrast ->
            val first = BadgeView(app)
            val second = BadgeView(app)
            first.showBadge("会员", badge("#fb7299"))
            val tint = first.backgroundTintList
            checkNotNull(tint)
            assertTrue(ColorUtils.calculateContrast(Color.WHITE, tint.defaultColor) >= 4.5)
            val afterFirst = first.tintSets
            val beforeSecond = second.tintSets
            contrast.clearInvocations()

            first.showBadge("会员", badge("#fb7299"))
            second.showBadge("会员", badge("#fb7299"))

            assertEquals(afterFirst, first.tintSets)
            assertEquals(beforeSecond + 1, second.tintSets)
            assertEquals(tint.defaultColor, second.backgroundTintList?.defaultColor)
            contrast.verifyNoInteractions()
        }
    }

    @Test
    fun cacheSeparatesColoursAndTextColours() {
        val view = BadgeView(app)
        view.showBadge("会员", badge("#fb7299"))
        val pink = view.backgroundTintList
        view.showBadge("大会员", badge("#0B91BE"))
        val blue = view.backgroundTintList
        assertNotEquals(pink?.defaultColor, blue?.defaultColor)
        view.showBadge("会员", badge("#fb7299"))
        assertEquals(pink?.defaultColor, view.backgroundTintList?.defaultColor)

        val darkText = BadgeView(app).apply { setTextColor(Color.BLACK) }
        darkText.showBadge("会员", badge("#fb7299"))
        val darkTint = darkText.backgroundTintList
        checkNotNull(darkTint)
        assertNotEquals(pink?.defaultColor, darkTint.defaultColor)
        assertTrue(ColorUtils.calculateContrast(Color.BLACK, darkTint.defaultColor) >= 4.5)
    }

    @Test
    fun missingOrUnusableColoursKeepTheDefaultBackground() {
        val view = BadgeView(app)
        view.showBadge("会员", badge("#fb7299"))
        repeat(2) {
            for (color in listOf(null, "", "damaged", "#80fb7299")) {
                view.showBadge("会员", badge(color))
                assertEquals(View.VISIBLE, view.visibility)
                assertEquals("会员", view.text.toString())
                assertNull(view.backgroundTintList)
            }
        }
        view.showBadge("会员", null)
        assertEquals(View.GONE, view.visibility)
        assertNull(view.backgroundTintList)
    }
}
