package com.xx.blbl.platform

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.core.graphics.ColorUtils.compositeColors
import com.xx.blbl.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeContrastTest {
    /** 4.5 is what WCAG asks for small text. The tabs are the hardest place: they lie on glass. */
    @Test
    fun theQuietTextOfTheTabsCanBeReadInEveryTheme() {
        val themes = mapOf(
            "dark" to R.style.DarkTheme,
            "light" to R.style.LightTheme,
            "classic" to R.style.ClassicsTheme,
            "pink" to R.style.PinkTheme,
            "blue" to R.style.BlueTheme,
            "purple" to R.style.PurpleTheme,
            "red" to R.style.RedTheme,
            "black" to R.style.BlackTheme
        )
        val app = RuntimeEnvironment.getApplication()
        val tooPale = themes.mapValues { (_, theme) ->
            val themed = ContextThemeWrapper(app, theme)
            // The dark theme is clear, above a backdrop that starts from this colour.
            val page = compositeColors(
                themed.color(R.attr.backgroundColor),
                app.getColor(R.color.tv_base)
            )
            val bar = compositeColors(themed.color(R.attr.tvGlass), page)
            calculateContrast(themed.color(android.R.attr.textColorSecondary), bar)
        }.filterValues { it < 4.5 }
        assertEquals(emptyMap<String, Double>(), tooPale)
    }

    private fun Context.color(attribute: Int): Int {
        val values = obtainStyledAttributes(intArrayOf(attribute))
        return values.getColor(0, 0).also { values.recycle() }
    }
}
