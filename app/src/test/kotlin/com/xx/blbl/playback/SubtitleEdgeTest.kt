package com.xx.blbl.playback

import android.graphics.Color
import android.util.TypedValue
import android.view.accessibility.CaptioningManager
import android.view.accessibility.CaptioningManager.CaptionStyle
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.playback.SubtitleStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** The 描边/加粗 subtitle options only restyle the default look; the system style still wins. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SubtitleEdgeTest : PageTest() {
    private lateinit var shadow: ShadowCaptioningManager
    private lateinit var caption: TextView

    @Before
    fun setupCaptioning() {
        shadow = Shadow.extract(app.getSystemService(CaptioningManager::class.java))
        shadow.setEnabled(false)
        caption = AppCompatTextView(activity)
        caption.setTextSize(TypedValue.COMPLEX_UNIT_PX, 45f)
    }

    @After
    fun resetCaptioning() {
        shadow.setEnabled(false)
        shadow.setUserStyle(Color.WHITE, Color.BLACK, 0, Color.BLACK, Color.TRANSPARENT, null)
        Look.prefs(activity).edit().remove("subtitleEdge").commit()
    }

    private fun edge(value: Int) {
        Look.prefs(activity).edit().putInt("subtitleEdge", value).commit()
    }

    @Test
    fun defaultLookIsUnchangedWithoutTheOption() {
        edge(0)
        SubtitleStyle.apply(caption)
        assertEquals(Color.WHITE, caption.currentTextColor)
        assertEquals(0f, caption.paint.shadowLayerRadius)
        assertFalse(caption.typeface.isBold)
    }

    @Test
    fun outlineOptionAddsADarkEdgeAndTurningItOffClearsIt() {
        edge(1)
        SubtitleStyle.apply(caption)
        assertEquals(Color.WHITE, caption.currentTextColor)
        assertTrue(caption.paint.shadowLayerRadius > 0f)
        assertEquals(Color.BLACK, caption.paint.shadowLayerColor)
        assertFalse(caption.typeface.isBold)

        edge(0)
        SubtitleStyle.apply(caption)
        assertEquals(0f, caption.paint.shadowLayerRadius)
    }

    @Test
    fun boldOptionBoldsWithoutAnEdgeAndTurningItOffRestores() {
        edge(2)
        SubtitleStyle.apply(caption)
        assertTrue(caption.paint.isFakeBoldText)
        assertEquals(0f, caption.paint.shadowLayerRadius)

        edge(0)
        SubtitleStyle.apply(caption)
        assertFalse(caption.paint.isFakeBoldText)
    }

    @Test
    fun systemCaptionStyleWinsOverTheOptions() {
        shadow.setUserStyle(
            Color.YELLOW,
            Color.BLUE,
            CaptionStyle.EDGE_TYPE_NONE,
            Color.RED,
            Color.TRANSPARENT,
            null
        )
        shadow.setEnabled(true)
        edge(1)
        SubtitleStyle.apply(caption)
        assertEquals(Color.YELLOW, caption.currentTextColor)
        assertEquals(0f, caption.paint.shadowLayerRadius)
        assertFalse(caption.typeface.isBold)

        edge(2)
        SubtitleStyle.apply(caption)
        assertFalse(caption.paint.isFakeBoldText)

        // The system's own outline edge keeps its color.
        shadow.setUserStyle(
            Color.YELLOW,
            Color.BLUE,
            CaptionStyle.EDGE_TYPE_OUTLINE,
            Color.RED,
            Color.TRANSPARENT,
            null
        )
        SubtitleStyle.apply(caption)
        assertEquals(Color.RED, caption.paint.shadowLayerColor)
    }
}
