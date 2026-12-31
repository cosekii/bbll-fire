package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent
import android.view.KeyEvent.KEYCODE_BACK
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveQualityModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Live settings panel opened from button_live_settings without a MENU key. */
class LiveSettingsKeyTest : PlayerViewTest() {
    @Test
    fun liveSettingsButtonWithoutMenuKeyReachesRatioAndDanmakuAndBackReturnsFocus() {
        play()
        // As in PlayerLoader.playLive: exo_settings is hidden, only button_live_settings is shown.
        view.showSettingButton(false)
        view.showHideLiveSettingButton(true)
        settings.setLiveQualities(
            json<List<LiveQualityModel>>(
                """[{"qn":10000,"desc":"原画"},{"qn":250,"desc":"超清"}]"""
            ),
            10000
        )
        view.showController()
        idle(400)
        val opener = find<View>(R.id.button_live_settings)
        assertTrue(opener.requestFocus())
        opener.performClick()
        idle(400)

        assertEquals(
            listOf(
                text(R.string.setting),
                "${text(R.string.video_quality)} 原画",
                "${text(R.string.screen_ratio)} " +
                    app.resources.getStringArray(R.array.screen_ratios)[0],
                text(R.string.dm_setting),
                text(R.string.sleep_timer)
            ),
            rows()
        )
        assertEquals("focus starts on the quality row", 1, focusedRow())

        // Only direction, center and back keys: quality -> screen ratio.
        moveToRow(2)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        idle(400)
        assertEquals(text(R.string.screen_ratio), rows()[0])
        press(KEYCODE_BACK)
        idle(400)
        assertEquals(text(R.string.setting), rows()[0])

        moveToRow(3)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        idle(400)
        assertEquals(text(R.string.dm_setting), rows()[0])
        press(KEYCODE_BACK)
        idle(400)
        assertEquals(text(R.string.setting), rows()[0])

        // One BACK from the main page closes the panel and focuses button_live_settings.
        press(KEYCODE_BACK)
        idle(400)
        assertFalse(settings.isShown)
        assertEquals(R.id.button_live_settings, focusedId())
    }

    @Test
    fun liveSettingsButtonShowsAndReadsSettingsLikeTheVideoButton() {
        play()
        view.showSettingButton(false)
        view.showHideLiveSettingButton(true)
        view.showController()
        idle(400)

        val opener = find<View>(R.id.button_live_settings)
        assertTrue(opener.isShown)
        assertEquals(text(R.string.setting), opener.contentDescription)
        assertEquals(
            find<View>(R.id.exo_settings).contentDescription,
            opener.contentDescription
        )
        assertTrue(opener.requestFocus())
        idle(100)
        assertEquals(text(R.string.setting), textOf(R.id.tv_player_action_text))
    }

    private fun moveToRow(target: Int) {
        repeat(10) {
            if (focusedRow() == target) return
            val from = checkNotNull(view.findFocus())
            val direction = if (focusedRow() < target) View.FOCUS_DOWN else View.FOCUS_UP
            checkNotNull(from.focusSearch(direction)).requestFocus()
            idle(100)
        }
        assertEquals(target, focusedRow())
    }

    private fun focusedRow(): Int {
        val focused = view.findFocus() ?: return RecyclerView.NO_POSITION
        val row = generateSequence<View>(focused) { it.parent as? View }
            .firstOrNull { it.parent == list }
        return if (row == null) RecyclerView.NO_POSITION else list.getChildAdapterPosition(row)
    }
}
