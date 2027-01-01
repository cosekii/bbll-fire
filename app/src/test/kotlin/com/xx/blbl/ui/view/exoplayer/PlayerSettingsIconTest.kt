package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.xx.blbl.R
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSettingsIconTest : PlayerIconTestBase() {
    @Test
    fun vodAndLiveSettingsShareGearIconPaddingAndRenderedPixels() {
        play()
        view.showController()
        idle(500)
        assertEquals(R.drawable.icon_setting, picture(R.id.exo_settings))
        assertEquals(R.drawable.icon_setting, picture(R.id.button_live_settings))
        val exoView = find<View>(R.id.exo_settings)
        val liveView = find<View>(R.id.button_live_settings)
        assertEquals(liveView.paddingLeft, exoView.paddingLeft)
        assertEquals(liveView.paddingTop, exoView.paddingTop)

        val exoBmp = renderIcon(R.id.exo_settings)
        val liveBmp = renderIcon(R.id.button_live_settings)
        val exo = measureIcon(exoBmp)
        val live = measureIcon(liveBmp)
        assertEquals(live.width, exo.width)
        assertEquals(live.height, exo.height)
        assertTrue(
            "exo bbox offset (${exo.dxBbox}, ${exo.dyBbox})",
            abs(exo.dxBbox) <= 0.6 && abs(exo.dyBbox) <= 0.6
        )
        var maxAlphaDiff = 0
        for (i in 0 until exoBmp.width * exoBmp.height) {
            val x = i % exoBmp.width
            val y = i / exoBmp.width
            val diff = abs((exoBmp.getPixel(x, y) ushr 24) - (liveBmp.getPixel(x, y) ushr 24))
            if (diff > maxAlphaDiff) maxAlphaDiff = diff
        }
        assertTrue("exo vs live settings alpha diff=$maxAlphaDiff", maxAlphaDiff <= 4)
    }

    @Test
    fun vodAndLiveSettingsButtonsOpenTheSamePanelWithoutLabelChanges() {
        play()
        view.showController()
        idle(500)
        bar.setShown(true, R.id.exo_settings, R.id.button_live_settings)
        val exoBtn = find<View>(R.id.exo_settings)
        val liveBtn = find<View>(R.id.button_live_settings)
        val expectedLabel = app.getString(R.string.setting)
        assertEquals(expectedLabel, exoBtn.contentDescription.toString())
        assertEquals(expectedLabel, liveBtn.contentDescription.toString())

        exoBtn.requestFocus()
        idle(100)
        exoBtn.performClick()
        idle(400)
        assertTrue(settings.isShown)
        val exoRows = rows()
        assertTrue(exoRows.isNotEmpty())
        press(KeyEvent.KEYCODE_BACK)
        idle(400)
        assertFalse(settings.isShown)

        view.showController()
        idle(300)
        bar.setShown(true, R.id.exo_settings, R.id.button_live_settings)
        liveBtn.requestFocus()
        idle(100)
        liveBtn.performClick()
        idle(400)
        assertTrue(settings.isShown)
        assertEquals(exoRows, rows())
        press(KeyEvent.KEYCODE_BACK)
        idle(300)
    }

    @Test
    fun audioTrackRowKeepsSliderAndDmSettingRowUsesDmEnableIcon() {
        play()
        view.showController()
        idle(500)
        bar.setShown(true, R.id.exo_settings)
        find<View>(R.id.exo_settings).performClick()
        idle(400)
        assertTrue(settings.isShown)
        assertEquals(R.drawable.player_icon_setting, rowIcon(R.string.audioTrack))
        assertEquals(R.drawable.icon_dm_enable, rowIcon(R.string.dm_setting))
    }

    private fun rowIcon(titleRes: Int): Int? {
        val adapter = checkNotNull(list.adapter)
        for (position in 0 until adapter.itemCount) {
            if (adapter.getItemViewType(position) == 1) continue
            val holder = adapter.createViewHolder(list, adapter.getItemViewType(position))
            adapter.bindViewHolder(holder, position)
            val row = holder.itemView
            val title = row.findViewById<TextView>(R.id.text_view_primary).text.toString()
            if (title == app.getString(titleRes)) {
                val icon = row.findViewById<ImageView>(R.id.imageView)
                return shadowOf(icon.drawable).createdFromResId
            }
        }
        return null
    }
}
