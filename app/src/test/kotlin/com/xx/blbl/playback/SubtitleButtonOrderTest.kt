package com.xx.blbl.playback

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Where the bar's subtitle button sits and how many remote keys toggle a subtitle. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class SubtitleButtonOrderTest : PageTest() {
    private fun pv() = checkNotNull(page.playerView)

    private fun bar() = pv().appController

    private fun focused(): View? = activity.currentFocus ?: pv().findFocus()

    private fun focusedId() = focused()?.id

    private fun startVod(languages: String? = null) {
        open(
            Bundle().apply {
                putSerializable("model", video(1, 11, ""","owner":{"mid":"3","name":"测试UP"}"""))
            },
            useFakeView = false
        )
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(500)
        if (languages != null) {
            state.showSubtitles(json<List<SubtitleInfoModel>>(languages))
            idle(300)
        }
    }

    private fun pressRemote(key: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        idle(400)
    }

    private fun nameOf(id: Int): String = app.resources.getResourceEntryName(id)

    private fun names(ids: List<Int?>) = ids.map { it?.let(::nameOf) ?: "null" }

    private fun allActionIds() = listOf(
        R.id.button_play, R.id.button_previous, R.id.button_next,
        R.id.button_rewind, R.id.button_fast_forward, R.id.button_dm_switch,
        R.id.exo_settings, R.id.button_choose_episode, R.id.button_more, R.id.button_comments,
        R.id.button_up_info, R.id.button_subtitle, R.id.button_chapters,
        R.id.button_related, R.id.button_repeat, R.id.button_live_settings, R.id.button_restart
    )

    private fun expectedOrder() = listOf(
        R.id.button_play, R.id.button_previous, R.id.button_next,
        R.id.button_rewind, R.id.button_fast_forward, R.id.button_dm_switch,
        R.id.button_subtitle, R.id.exo_settings, R.id.button_choose_episode, R.id.button_more,
        R.id.button_comments, R.id.button_up_info, R.id.button_chapters,
        R.id.button_related, R.id.button_repeat, R.id.button_live_settings, R.id.button_restart
    )

    @Test
    fun subtitleSitsAfterDanmakuInLayoutAndEveryButtonKeepsItsOrder() {
        startVod(oneLang)
        pv().showController()
        idle(500)
        bar().setShown(true, *allActionIds().toIntArray())
        idle(300)

        val outer = bar().findViewById<ViewGroup>(R.id.view_bottom_controller)
        val row = outer.getChildAt(0) as ViewGroup
        val childIds = (0 until row.childCount).map { row.getChildAt(it).id }
        assertEquals(names(expectedOrder()), names(childIds))

        val inRowOrder = expectedOrder().map { bar().findViewById<View>(it).left }
        assertEquals("screen left-to-right matches layout order", inRowOrder.sorted(), inRowOrder)

        bar().findViewById<View>(R.id.button_play).requestFocus()
        idle(100)
        val rightWalk = mutableListOf(focusedId())
        repeat(expectedOrder().size - 1) {
            pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue(
                "focus on visible button, was ${names(listOf(focusedId()))}",
                focused()?.isShown == true
            )
            rightWalk += focusedId()
        }
        assertEquals(names(expectedOrder()), names(rightWalk))

        val leftWalk = mutableListOf(focusedId())
        repeat(expectedOrder().size - 1) {
            pressRemote(KeyEvent.KEYCODE_DPAD_LEFT)
            assertTrue("focus on visible button", focused()?.isShown == true)
            leftWalk += focusedId()
        }
        assertEquals(names(expectedOrder().asReversed()), names(leftWalk))
    }

    @Test
    fun subtitleIsBesideDanmakuOrRightAfterPlaybackButtonsWhenDanmakuHidden() {
        startVod(oneLang)
        pv().showController()
        idle(500)
        assertTrue(bar().findViewById<View>(R.id.button_dm_switch).isShown)
        assertTrue(bar().findViewById<View>(R.id.button_subtitle).isShown)

        // Default: danmaku switch shown between play and subtitle.
        bar().findViewById<View>(R.id.button_play).requestFocus()
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.button_dm_switch, focusedId())
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.button_subtitle, focusedId())
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(R.id.button_dm_switch, focusedId())

        // Danmaku switch hidden: subtitle sits right after play.
        pv().showHideDmSwitchButton(false)
        assertEquals(View.GONE, bar().findViewById<View>(R.id.button_dm_switch).visibility)
        bar().findViewById<View>(R.id.button_play).requestFocus()
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.button_subtitle, focusedId())
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.exo_settings, focusedId())
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(R.id.button_subtitle, focusedId())
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(R.id.button_play, focusedId())

        // All playback buttons shown, danmaku hidden: subtitle follows fast-forward directly.
        pv().showHideNextPrevious(true)
        pv().showHideFfRe(true)
        pv().showHideDmSwitchButton(false)
        bar().findViewById<View>(R.id.button_fast_forward).requestFocus()
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.button_subtitle, focusedId())
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.exo_settings, focusedId())

        // Without subtitles it is GONE and never takes focus on LEFT or RIGHT.
        pv().showHideSubtitleButton(false)
        assertEquals(View.GONE, bar().findViewById<View>(R.id.button_subtitle).visibility)
        bar().findViewById<View>(R.id.button_fast_forward).requestFocus()
        repeat(20) {
            pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue(focused()?.isShown == true)
            assertFalse(focusedId() == R.id.button_subtitle)
        }
        repeat(20) {
            pressRemote(KeyEvent.KEYCODE_DPAD_LEFT)
            assertTrue(focused()?.isShown == true)
            assertFalse(focusedId() == R.id.button_subtitle)
        }
    }

    @Test
    fun singleLanguageSubtitleTurnsOnAndOffFromCleanPicture() {
        startVod(oneLang)
        assertEquals(1, state.subtitle) // offered size 1 means off

        val onKeys = toggleFromCleanPicture("中文")
        assertEquals(
            listOf("UP", "RIGHT", "RIGHT", "OK", "UP", "OK", "BACK"),
            onKeys
        )
        assertEquals(0, state.subtitle)
        assertEquals(0, pv().settings().currentSubtitle)
        assertCleanPicture()

        val offKeys = toggleFromCleanPicture("关")
        assertEquals(
            listOf("UP", "RIGHT", "RIGHT", "OK", "DOWN", "OK", "BACK"),
            offKeys
        )
        assertEquals(1, state.subtitle)
        assertEquals("关", subtitleRowValue())
        assertCleanPicture()
    }

    @Test
    fun bilingualPairSubtitleTurnsOnAndOffFromCleanPicture() {
        startVod(twoLang)
        assertEquals(3, state.subtitle) // 中文, English, 中文 + English offered, plus 关 in view

        val onPair = toggleFromCleanPicture("中文 + English")
        assertEquals(
            listOf("UP", "RIGHT", "RIGHT", "OK", "UP", "OK", "BACK"),
            onPair
        )
        assertEquals(2, state.subtitle)
        assertCleanPicture()

        val offPair = toggleFromCleanPicture("关")
        assertEquals(
            listOf("UP", "RIGHT", "RIGHT", "OK", "DOWN", "OK", "BACK"),
            offPair
        )
        assertEquals(3, state.subtitle)
        assertCleanPicture()
    }

    @Test
    fun singleTrackInTwoLanguageVideoTurnsOnAndOffInNineKeys() {
        startVod(twoLang)
        val onZh = toggleFromCleanPicture("中文")
        assertEquals(
            listOf("UP", "RIGHT", "RIGHT", "OK", "UP", "UP", "UP", "OK", "BACK"),
            onZh
        )
        assertEquals(0, state.subtitle)
        assertCleanPicture()

        val offZh = toggleFromCleanPicture("关")
        assertEquals(
            listOf("UP", "RIGHT", "RIGHT", "OK", "DOWN", "DOWN", "DOWN", "OK", "BACK"),
            offZh
        )
        assertEquals(3, state.subtitle)
        assertCleanPicture()
    }

    @Test
    fun repeatToggleWithoutResettingLastButtonNeedsFiveKeysForOneLanguage() {
        startVod(oneLang)
        toggleFromCleanPicture("中文")
        // lastAction stays on button_subtitle, so UP lands on it directly without RIGHT.
        val offKeys = toggleFromCleanPicture("关", resetLastAction = false)
        assertEquals(listOf("UP", "OK", "DOWN", "OK", "BACK"), offKeys)
        assertCleanPicture()
        val onKeys = toggleFromCleanPicture("中文", resetLastAction = false)
        assertEquals(listOf("UP", "OK", "UP", "OK", "BACK"), onKeys)
        assertCleanPicture()
    }

    @Test
    fun menuPathAStillTogglesWithoutExtraKeys() {
        startVod(oneLang)
        assertEquals(
            listOf("MENU", "DOWN", "DOWN", "OK", "UP", "OK"),
            toggleViaMenu("中文")
        )
        assertEquals(0, state.subtitle)
        assertEquals(
            listOf("MENU", "DOWN", "DOWN", "OK", "DOWN", "OK"),
            toggleViaMenu("关")
        )
        assertEquals(1, state.subtitle)

        startVod(twoLang)
        state.chooseSubtitle(checkNotNull(state.subtitles).size)
        idle(200)
        val twoOn = toggleViaMenu("中文")
        val up3 = listOf("UP", "UP", "UP")
        assertEquals(listOf("MENU", "DOWN", "DOWN", "OK") + up3 + listOf("OK"), twoOn)
        assertEquals(0, state.subtitle)
        val twoOff = toggleViaMenu("关")
        assertEquals(
            listOf("MENU", "DOWN", "DOWN", "OK") +
                listOf("DOWN", "DOWN", "DOWN") + listOf("OK"),
            twoOff
        )
        assertEquals(3, state.subtitle)
    }

    private fun moveListFocusTo(target: String): MutableList<String> {
        val keys = mutableListOf<String>()
        val list = settingsList()
        var guard = 0
        while (rowTitles().getOrNull(focusedRowPosition()) != target && guard++ < 12) {
            val titles = rowTitles()
            val targetPos = titles.indexOf(target)
            assertTrue("target $target in rows $titles", targetPos > 0)
            val cur = focusedRowPosition()
            assertTrue("focus inside settings list, was ${focused()}", cur >= 0)
            val dir = if (cur < targetPos) View.FOCUS_DOWN else View.FOCUS_UP
            val from = checkNotNull(focused()) { "nothing focused" }
            val next = checkNotNull(from.focusSearch(dir)) {
                "focusSearch found nothing toward $target"
            }
            assertTrue(generateSequence(next) { it.parent as? View }.any { it === list })
            keys += if (dir == View.FOCUS_UP) "UP" else "DOWN"
            next.requestFocus()
            idle(200)
        }
        assertEquals(target, rowTitles().getOrNull(focusedRowPosition()))
        return keys
    }

    /** MENU -> 设置主面板“字幕”行 -> 选目标；选完直接关闭整个面板回干净画面。 */
    private fun toggleViaMenu(target: String): List<String> {
        cleanPicture()
        val keys = mutableListOf("MENU")
        pressRemote(KeyEvent.KEYCODE_MENU)
        assertTrue("settings panel opened", pv().settings().isShowing)
        // Move down from wherever the main page focused until the 字幕 row is focused.
        var guard = 0
        while (rowTitles().getOrNull(focusedRowPosition()) != "字幕" && guard++ < 12) {
            val from = checkNotNull(focused())
            val next = checkNotNull(from.focusSearch(View.FOCUS_DOWN))
            keys += "DOWN"
            next.requestFocus()
            idle(200)
        }
        assertEquals("字幕", rowTitles().getOrNull(focusedRowPosition()))
        keys += "OK"
        pressRemote(KeyEvent.KEYCODE_DPAD_CENTER)
        idle(300)
        keys += moveListFocusTo(target)
        keys += "OK"
        pressRemote(KeyEvent.KEYCODE_DPAD_CENTER)
        idle(400)
        var backGuard = 0
        while (pv().settings().isShowing || pv().appController.isShown) {
            if (backGuard++ >= 3) break
            keys += "BACK"
            pressRemote(KeyEvent.KEYCODE_BACK)
        }
        return keys
    }

    @Test
    fun switchingToVideoWithoutSubtitlesMovesFocusOffHiddenButton() {
        startVod(oneLang)
        cleanPicture()
        pressRemote(KeyEvent.KEYCODE_DPAD_UP)
        var guard = 0
        while (focusedId() != R.id.button_subtitle && guard++ < 20) {
            pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        assertEquals(R.id.button_subtitle, focusedId())

        // What MediaLoader.load calls when the next video starts.
        state.showSubtitles(null)
        idle(300)
        assertEquals(View.GONE, bar().findViewById<View>(R.id.button_subtitle).visibility)
        val landed = focused()
        assertTrue(
            "focus on a visible button, was $landed (${landed?.id?.let(::nameOf)}) " +
                "isShown=${landed?.isShown}",
            landed is ImageView && landed.isShown
        )
        assertEquals(R.id.button_play, landed?.id)

        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(focused()?.isShown == true)

        // Hiding the button while another button has focus leaves that focus alone.
        val settingsBtn = bar().findViewById<View>(R.id.exo_settings)
        state.showSubtitles(json<List<SubtitleInfoModel>>(oneLang))
        idle(200)
        settingsBtn.requestFocus()
        idle(100)
        state.showSubtitles(null)
        idle(200)
        assertEquals(R.id.exo_settings, focusedId())
    }

    @Test
    fun panelOpenedFromSubtitleButtonAlsoReturnsFocusToVisibleButtonAfterVideoSwitch() {
        startVod(oneLang)
        cleanPicture()
        pressRemote(KeyEvent.KEYCODE_DPAD_UP)
        var guard = 0
        while (focusedId() != R.id.button_subtitle && guard++ < 20) {
            pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        pressRemote(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(pv().settings().isShowing)

        state.showSubtitles(null)
        idle(300)
        pressRemote(KeyEvent.KEYCODE_BACK)
        idle(300)
        assertFalse(pv().settings().isShowing)
        val landed = focused()
        assertTrue("focus on a visible action button, was $landed", landed?.isShown == true)
        assertTrue(allActionIds().contains(landed?.id))
    }

    private val oneLang = """[{"id":"1","lan":"zh","lan_doc":"中文"}]"""
    private val twoLang =
        """[{"id":"1","lan":"zh","lan_doc":"中文"},{"id":"2","lan":"en","lan_doc":"English"}]"""

    private fun assertCleanPicture() {
        assertFalse("settings closed", pv().settings().isShowing)
        assertFalse("control bar hidden back to clean picture", pv().appController.isShown)
        assertTrue("focus back on the picture, was ${focused()}", focused() === pv())
        assertTrue("player page still open", page.isAdded)
    }

    private fun cleanPicture(resetLastAction: Boolean = true) {
        if (resetLastAction) {
            pv().showController()
            idle(500)
            bar().findViewById<View>(R.id.button_play).requestFocus()
            idle(100)
            // LEFT on the leftmost button keeps focus on play and remembers it as lastAction.
            bar().navigate(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
            idle(100)
        }
        pv().hideController()
        idle(1000)
        if (focused() !== pv()) pv().requestFocus()
        idle(100)
        assertFalse(pv().appController.isShown)
    }

    private fun subtitleRowValue(): String {
        // Row 3 of the main settings list (index 3: header is 0)
        val adapter = settingsList().adapter ?: return ""
        val holder = adapter.createViewHolder(settingsList(), adapter.getItemViewType(3))
        adapter.bindViewHolder(holder, 3)
        val value = holder.itemView.findViewById<TextView>(R.id.text_view_sub)?.text?.toString()
        return if (value == "关闭") "关" else value.orEmpty()
    }

    private fun settingsList(): RecyclerView =
        pv().settings().children.filterIsInstance<RecyclerView>().first()

    private fun rowTitles(): List<String?> {
        val list = settingsList()
        val adapter = list.adapter ?: return emptyList()
        return (0 until adapter.itemCount).map { i ->
            val holder = adapter.createViewHolder(list, adapter.getItemViewType(i))
            adapter.bindViewHolder(holder, i)
            holder.itemView.findViewById<TextView>(R.id.text_view_primary)?.text?.toString()
        }
    }

    private fun focusedRowPosition(): Int {
        val list = settingsList()
        val f = focused() ?: return RecyclerView.NO_POSITION
        val row = generateSequence(f) { it.parent as? View }.firstOrNull { it.parent == list }
        return if (row != null) list.getChildAdapterPosition(row) else RecyclerView.NO_POSITION
    }

    /**
     * From clean picture to the subtitle bar button, into its list, choose [target] and back to
     * clean picture. Returns every remote key pressed. Direction steps inside the settings list
     * use the framework's focusSearch, as Android's ViewRootImpl does for D-pad keys.
     */
    private fun toggleFromCleanPicture(
        target: String,
        resetLastAction: Boolean = true
    ): List<String> {
        cleanPicture(resetLastAction)
        if (!resetLastAction) assertCleanPicture()
        val keys = mutableListOf<String>()

        fun remote(key: Int, name: String) {
            keys += name
            pressRemote(key)
        }
        remote(KeyEvent.KEYCODE_DPAD_UP, "UP")
        var guard = 0
        while (focusedId() != R.id.button_subtitle && guard++ < 20) {
            remote(KeyEvent.KEYCODE_DPAD_RIGHT, "RIGHT")
        }
        assertEquals("reached subtitle button on the bar", R.id.button_subtitle, focusedId())
        remote(KeyEvent.KEYCODE_DPAD_CENTER, "OK")
        assertTrue("subtitle list opened", pv().settings().isShowing)
        keys += moveListFocusTo(target)
        remote(KeyEvent.KEYCODE_DPAD_CENTER, "OK")

        guard = 0
        while (pv().settings().isShowing || pv().appController.isShown) {
            if (guard++ >= 4) break
            remote(KeyEvent.KEYCODE_BACK, "BACK")
        }
        return keys
    }
}
