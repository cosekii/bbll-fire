package com.xx.blbl.playback

import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.accessibility.CaptioningManager
import android.view.accessibility.CaptioningManager.CaptionStyle
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.ui.playback.SubtitleStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** SubtitleStyle restores the view's default typeface when system captions stop setting one. */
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
    fun helperRestoresEachViewsOwnTypefaceIncludingNullAndSerif() {
        val serifView = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 45f)
            typeface = Typeface.SERIF
        }
        val serifDefault = serifView.typeface

        val nullView = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 45f)
            typeface = null
        }
        assertNull(nullView.typeface)

        systemStyle("monospace")
        SubtitleStyle.apply(serifView)
        SubtitleStyle.apply(nullView)
        assertEquals(Typeface.create("monospace", 0), serifView.typeface)
        assertEquals(Typeface.create("monospace", 0), nullView.typeface)

        // Case 2: system style still enabled but has no typeface.
        systemStyle(null)
        SubtitleStyle.apply(serifView)
        SubtitleStyle.apply(nullView)
        assertEquals(serifDefault, serifView.typeface)
        assertNull(nullView.typeface)

        // Re-apply monospace, then disable captions: restores each view's own default.
        systemStyle("monospace")
        SubtitleStyle.apply(serifView)
        SubtitleStyle.apply(nullView)
        shadow.setEnabled(false)
        SubtitleStyle.apply(serifView)
        SubtitleStyle.apply(nullView)
        assertEquals(serifDefault, serifView.typeface)
        assertNull(nullView.typeface)
    }
}
