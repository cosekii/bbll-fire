package com.xx.blbl.ui.view.exoplayer

import com.xx.blbl.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sleep timer row on the live settings main page. */
class SleepSettingsPanelTest : PlayerViewTest() {
    private fun openLive() {
        view.showHideLiveSettingButton(true)
        view.showHideSettingView(true)
        idle(400)
    }

    @Test
    fun liveMainPageHasSleepRowAtIndexFourAndOpensIt() {
        openLive()
        assertEquals(5, rows().size)
        assertEquals(text(R.string.sleep_timer), rows()[4])

        settings.sleepStatus("剩 25 分钟")
        idle(100)
        assertEquals("${text(R.string.sleep_timer)} 剩 25 分钟", rows()[4])

        var opened = 0
        settings.onSleepTimer = { opened++ }
        choose(4)
        assertEquals(1, opened)

        view.showHideSettingView(false)
        idle(400)
        settings.sleepStatus("剩 10 分钟")
        view.showHideSettingView(true)
        idle(400)
        assertEquals("${text(R.string.sleep_timer)} 剩 10 分钟", rows()[4])

        settings.focusSleep()
        idle(200)
        val holder = list.findContainingViewHolder(list.findFocus())
        assertEquals(4, holder?.bindingAdapterPosition)
    }

    @Test
    fun videoMainPageDoesNotGetSleepRow() {
        view.showHideSettingView(true)
        idle(400)
        assertEquals(8, rows().size)
        assertTrue(rows().none { it.contains(text(R.string.sleep_timer)) })
    }
}
