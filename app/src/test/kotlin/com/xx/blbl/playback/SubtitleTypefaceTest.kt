package com.xx.blbl.playback

import android.graphics.Color
import android.graphics.Typeface
import android.view.accessibility.CaptioningManager
import android.view.accessibility.CaptioningManager.CaptionStyle
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.playback.SubtitleStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** SubtitleStyle restores the theme's font on text_subtitle when system captions stop setting one. */
class SubtitleTypefaceTest : PageTest() {
    private lateinit var shadow: ShadowCaptioningManager

    @Before
    fun setupCaptioning() {
        shadow = Shadow.extract(
            app.getSystemService(CaptioningManager::class.java)
        )
        shadow.setEnabled(false)
        shadow.setUserStyle(
            Color.WHITE,
            Color.BLACK,
            CaptionStyle.EDGE_TYPE_NONE,
            Color.BLACK,
            Color.TRANSPARENT,
            null
        )
    }

    @After
    fun resetCaptioning() {
        shadow.setEnabled(false)
        shadow.setUserStyle(Color.WHITE, Color.BLACK, 0, Color.BLACK, Color.TRANSPARENT, null)
        Look.prefs(activity).edit().remove(Look.FONT).commit()
    }

    private fun systemStyle(family: String?) {
        shadow.setUserStyle(
            Color.YELLOW,
            Color.BLUE,
            0,
            Color.RED,
            Color.TRANSPARENT,
            family
        )
        shadow.setEnabled(true)
    }

    @Test
    fun pageRestoresSubtitleTypefaceWhenSystemCaptionsTurnOff() {
        open()
        val sub = find<TextView>(R.id.text_subtitle)
        val original = sub.typeface
        page.onResume()
        assertEquals(original, sub.typeface)

        systemStyle("monospace")
        page.onResume()
        assertEquals(Typeface.create("monospace", 0), sub.typeface)

        // System captions off: returns to Fire's own typeface, not the system monospace one.
        shadow.setEnabled(false)
        page.onResume()
        assertEquals(original, sub.typeface)
    }

    @Test
    fun pageRestoresSubtitleTypefaceWhenSystemStyleHasNoTypeface() {
        open()
        val sub = find<TextView>(R.id.text_subtitle)
        val original = sub.typeface

        systemStyle("serif")
        page.onResume()
        assertEquals(Typeface.create("serif", 0), sub.typeface)

        // System captions stay on, but the new style carries no typeface.
        systemStyle(null)
        page.onResume()
        assertEquals(original, sub.typeface)
    }

    @Test
    fun helperUsesThemeFontAsDefaultInsteadOfAViewsCurrentTypeface() {
        open()
        val sub = find<TextView>(R.id.text_subtitle)
        val themeFont = sub.typeface
        assertEquals(themeFont, AppCompatTextView(activity).typeface)

        val view = TextView(activity).apply { typeface = Typeface.MONOSPACE }
        shadow.setEnabled(false)
        SubtitleStyle.apply(view)
        assertEquals(
            "a view's preset monospace must not become the default",
            themeFont,
            view.typeface
        )

        systemStyle("serif")
        SubtitleStyle.apply(view)
        assertEquals(Typeface.create("serif", 0), view.typeface)

        systemStyle(null)
        SubtitleStyle.apply(view)
        assertEquals(themeFont, view.typeface)

        systemStyle("monospace")
        SubtitleStyle.apply(view)
        shadow.setEnabled(false)
        SubtitleStyle.apply(view)
        assertEquals(themeFont, view.typeface)
    }

    @Test
    fun pageRestoresSansSerifWhenLookFontSettingPicksSystemDefault() {
        Look.prefs(activity).edit().putInt(Look.FONT, 1).commit()
        Look.apply(activity)
        open()
        val sub = find<TextView>(R.id.text_subtitle)
        val systemFont = Typeface.create("sans-serif", Typeface.NORMAL)
        assertEquals(
            "look_font=1 makes text_subtitle use system default font",
            systemFont,
            sub.typeface
        )

        systemStyle("monospace")
        page.onResume()
        assertEquals(Typeface.create("monospace", 0), sub.typeface)

        shadow.setEnabled(false)
        page.onResume()
        assertEquals(systemFont, sub.typeface)
    }
}
