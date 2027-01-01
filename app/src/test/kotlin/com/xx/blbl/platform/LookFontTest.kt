package com.xx.blbl.platform

import android.graphics.Typeface
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 文字粗细「系统默认」的字体配置。 */
class LookFontTest : AppTest() {
    @After
    fun cleanUp() {
        preferences.edit().remove(Look.FONT).commit()
    }

    @Test
    fun systemDefaultFontIsAStringReferenceNotABareStringInTheTheme() {
        preferences.edit().putInt(Look.FONT, 1).commit()
        val context = ContextThemeWrapper(app, R.style.Theme_Blbl)
        Look.apply(context)

        // On API 21-25 a bare string in a theme leaves assetCookie=-1 (the XML pool); a @string
        // reference resolves to the app's pool and keeps STYLE_RESOURCE_ID non-zero.
        for (attr in listOf(android.R.attr.fontFamily, R.attr.fontFamily)) {
            val array = context.theme.obtainStyledAttributes(intArrayOf(attr))
            try {
                val value = TypedValue()
                assertTrue(array.getValue(0, value))
                assertEquals(TypedValue.TYPE_STRING, value.type)
                assertEquals("sans-serif", value.string.toString())
                assertEquals("sans-serif", array.getString(0))
                assertEquals(R.string.system_font_family, value.resourceId)
            } finally {
                array.recycle()
            }
        }
    }

    @Test
    fun systemDefaultFontInflatesTheCrashingCardRowWithSansSerif() {
        preferences.edit().putInt(Look.FONT, 1).commit()
        val context = ContextThemeWrapper(app, R.style.Theme_Blbl)
        Look.apply(context)

        // Line 8 of cell_video.xml is text_play_count, the AppCompatTextView in the crash stack.
        val card = LayoutInflater.from(context).inflate(R.layout.cell_video, null)
        val count = card.findViewById<TextView>(R.id.text_play_count)
        assertEquals(Typeface.create("sans-serif", Typeface.NORMAL), count.typeface)
    }
}
