package com.xx.blbl.playback

import android.graphics.Rect
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.ui.DanmakuView
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.settings.SettingsFragment
import com.xx.blbl.ui.settings.playerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Danmaku switch on the bar by default: settings default, saved choice, 4-key path, layout. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class DanmakuButtonDefaultTest : PageTest() {
    private val dmRowTitle = "显示弹幕开关按钮"
    private val oneLang = """[{"id":"1","lan":"zh","lan_doc":"中文"}]"""

    private val actionIds = listOf(
        R.id.button_play, R.id.button_previous, R.id.button_next,
        R.id.button_rewind, R.id.button_fast_forward, R.id.button_dm_switch,
        R.id.button_subtitle, R.id.exo_settings, R.id.button_choose_episode, R.id.button_more,
        R.id.button_comments, R.id.button_up_info, R.id.button_chapters,
        R.id.button_related, R.id.button_repeat, R.id.button_live_settings, R.id.button_restart
    )
    private val vodIds = actionIds.filter { it != R.id.button_live_settings }

    private fun pv() = checkNotNull(page.playerView)

    private fun bar() = pv().appController

    private fun dmButton() = bar().findViewById<View>(R.id.button_dm_switch)

    private fun danmakuView() = pv().findViewById<DanmakuView>(R.id.dmk_view)

    private fun focused(): View? = activity.currentFocus ?: pv().findFocus()

    private fun focusedId() = focused()?.id

    private fun nameOf(id: Int) = app.resources.getResourceEntryName(id)

    private fun names(ids: List<Int?>) = ids.map { it?.let(::nameOf) ?: "null" }

    private fun pressRemote(key: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        idle(400)
    }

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

    private fun startLive() {
        open(
            Bundle().apply {
                putSerializable(
                    "model",
                    json<VideoModel>(
                        """{"aid":6,"title":"room","redirect_url":"https://live.bilibili.com/6"}"""
                    )
                )
            },
            useFakeView = false
        )
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        fake.ready()
        idle(600)
    }

    private fun cleanPicture() {
        pv().showController()
        idle(500)
        bar().findViewById<View>(R.id.button_play).requestFocus()
        idle(100)
        bar().navigate(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        idle(100)
        pv().hideController()
        idle(1000)
        if (focused() !== pv()) pv().requestFocus()
        idle(100)
        assertFalse(pv().appController.isShown)
    }

    private fun assertCleanPicture() {
        assertFalse("settings closed", pv().settings().isShowing)
        assertFalse("control bar hidden", pv().appController.isShown)
        assertTrue("focus on picture, was ${focused()}", focused() === pv())
        assertTrue(page.isAdded)
    }

    private fun assertDmOn(on: Boolean) {
        assertEquals("dmEnable", on, pv().settings().dmEnable)
        assertEquals("dmSwitch saved", if (on) 1 else 0, preferences.getInt("dmSwitch", 1))
        assertEquals(
            "button description",
            text(if (on) R.string.dm_close else R.string.dm_open),
            dmButton().contentDescription.toString()
        )
        if (!on) {
            assertNull("danmaku engine released", danmakuView().danmakuPlayer)
            assertTrue("dmSwitch written to prefs", preferences.contains("dmSwitch"))
        }
    }

    private fun fourKeys() = listOf("UP", "RIGHT", "OK", "BACK")

    private fun toggleDmByBar(): List<String> {
        cleanPicture()
        assertCleanPicture()
        val keys = mutableListOf<String>()

        fun press(key: Int, name: String) {
            keys += name
            pressRemote(key)
        }
        press(KeyEvent.KEYCODE_DPAD_UP, "UP")
        assertEquals("UP lands on play", R.id.button_play, focusedId())
        press(KeyEvent.KEYCODE_DPAD_RIGHT, "RIGHT")
        assertEquals("RIGHT lands on danmaku switch", R.id.button_dm_switch, focusedId())
        press(KeyEvent.KEYCODE_DPAD_CENTER, "OK")
        assertFalse("panel stays closed on direct toggle", pv().settings().isShowing)
        press(KeyEvent.KEYCODE_BACK, "BACK")
        assertCleanPicture()
        return keys
    }

    private fun openSettings(): SettingsFragment {
        val settings = SettingsFragment()
        activity.showScreen(settings, "danmakuDefaultSettings")
        idle(300)
        return settings
    }

    private fun dmSetting(settings: SettingsFragment) =
        settings.playerSettings().first { it.title == dmRowTitle }

    private fun assertDmButtonShown(shown: Boolean) {
        pv().showController()
        idle(500)
        if (shown) {
            assertTrue("dm button shown on bar", dmButton().isShown)
        } else {
            assertFalse("dm button hidden on bar", dmButton().isShown)
        }
        pv().hideController()
        idle(300)
    }

    @Test
    fun defaultsToOnInPlayerAndInSettingsPage() {
        assertFalse(preferences.contains("showDmSwitch"))
        startVod(null)
        assertTrue("player default", state.showDanmakuSwitch)
        assertDmButtonShown(true)
        assertEquals("设置页默认", "开", dmSetting(openSettings()).value())
    }

    @Test
    fun savedFalseAndSavedTrueBothWinInPlayerAndSettings() {
        preferences.edit().putBoolean("showDmSwitch", false).commit()
        startVod(null)
        assertFalse(state.showDanmakuSwitch)
        assertDmButtonShown(false)
        val settings = openSettings()
        assertEquals("关", dmSetting(settings).value())
        dmSetting(settings).open?.invoke()
        idle(200)
        assertEquals("关->开保存 true", true, preferences.all["showDmSwitch"])
        assertEquals("开", dmSetting(settings).value())

        startVod(oneLang)
        assertTrue(state.showDanmakuSwitch)
        assertDmButtonShown(true)

        preferences.edit().putBoolean("showDmSwitch", false).commit()
        startVod(oneLang)
        assertFalse(state.showDanmakuSwitch)
        assertDmButtonShown(false)
    }

    @Test
    fun vodWithSubtitlesTogglesDanmakuInFourKeysOffAndOn() {
        startVod(oneLang)
        assertDmOn(true)
        assertEquals(fourKeys(), toggleDmByBar())
        assertDmOn(false)
        assertEquals(fourKeys(), toggleDmByBar())
        assertDmOn(true)
        assertNotNull("engine recreated after turning back on", danmakuView().danmakuPlayer)
    }

    @Test
    fun vodWithoutSubtitlesTurnsSavedOffDanmakuOnInFourKeys() {
        preferences.edit().putInt("dmSwitch", 0).commit()
        startVod(null)
        assertTrue("danmaku off saved", preferences.getInt("dmSwitch", 1) == 0)
        assertFalse(pv().settings().dmEnable)
        assertEquals(fourKeys(), toggleDmByBar())
        assertDmOn(true)
        assertEquals(fourKeys(), toggleDmByBar())
        assertDmOn(false)
    }

    @Test
    fun liveShowsDanmakuButtonByDefaultAndTogglesLiveDanmakuInFourKeys() {
        startLive()
        assertDmButtonShown(true)
        checkBarMatchesVisualOrder(
            listOf(R.id.button_play, R.id.button_dm_switch, R.id.button_live_settings),
            "live-default"
        )

        assertDmOn(true)
        assertEquals(fourKeys(), toggleDmByBar())
        assertDmOn(false)
        assertEquals(fourKeys(), toggleDmByBar())
        assertDmOn(true)
        // Live comments still flow into the recreated engine.
        pv().addOneDm(DanmakuItemData(1L, 0L, "虚构直播弹幕", 1, 25, 0xFFFFFF))
        assertNotNull(danmakuView().danmakuPlayer)

        preferences.edit().putBoolean("showDmSwitch", false).commit()
        startLive()
        assertFalse("saved false hides it in live", dmButton().isShown)
    }

    private fun settingsList() = pv().settings().children.filterIsInstance<RecyclerView>().first()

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

    @Test
    fun savedFalseKeepsMenuPathToDanmakuSwitchWorking() {
        preferences.edit().putBoolean("showDmSwitch", false).commit()
        startVod(oneLang)
        assertFalse(dmButton().isShown)
        cleanPicture()
        val keys = mutableListOf("MENU")
        pressRemote(KeyEvent.KEYCODE_MENU)
        assertTrue(pv().settings().isShowing)
        val target = text(R.string.dm_setting)
        var guard = 0
        while (rowTitles().getOrNull(focusedRowPosition()) != target && guard++ < 12) {
            val from = checkNotNull(focused())
            val next = checkNotNull(from.focusSearch(View.FOCUS_DOWN))
            keys += "DOWN"
            next.requestFocus()
            idle(200)
        }
        assertEquals(target, rowTitles().getOrNull(focusedRowPosition()))
        keys += "OK"
        pressRemote(KeyEvent.KEYCODE_DPAD_CENTER)
        idle(300)
        assertEquals(text(R.string.dm_switch), rowTitles().getOrNull(focusedRowPosition()))
        keys += "OK"
        pressRemote(KeyEvent.KEYCODE_DPAD_CENTER)
        idle(300)
        assertDmOn(false)
        var backGuard = 0
        while (pv().settings().isShowing || bar().isShown) {
            if (backGuard++ >= 3) break
            keys += "BACK"
            pressRemote(KeyEvent.KEYCODE_BACK)
        }
        assertCleanPicture()
        assertEquals(listOf("MENU") + List(6) { "DOWN" } + listOf("OK", "OK", "BACK", "BACK"), keys)
    }

    private fun expectedDefaultVod(withSubtitles: Boolean): List<Int> {
        val base = mutableListOf(
            R.id.button_play,
            R.id.button_dm_switch
        )
        if (withSubtitles) base += R.id.button_subtitle
        base += listOf(
            R.id.exo_settings,
            R.id.button_choose_episode,
            R.id.button_more,
            R.id.button_comments,
            R.id.button_up_info,
            R.id.button_related,
            R.id.button_repeat,
            R.id.button_restart
        )
        return base
    }

    private fun leftOnScreen(v: View): Int {
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return loc[0]
    }

    private fun checkBarMatchesVisualOrder(expectedIds: List<Int>, tag: String) {
        pv().showController()
        idle(500)
        assertTrue("$tag control bar shown", bar().isShown)
        assertTrue(
            "$tag bottom controller shown",
            bar().findViewById<View>(R.id.view_bottom_controller).isShown
        )
        val shown = actionIds.map { bar().findViewById<View>(it) }
            .filter { it.isShown && it.isEnabled && it.isFocusable }
            .sortedBy { leftOnScreen(it) }
        assertEquals("$tag screen order", names(expectedIds), names(shown.map { it.id }))

        val screenW = app.resources.displayMetrics.widthPixels
        val rects = shown.map { v ->
            val r = Rect()
            assertTrue("$tag rect of ${nameOf(v.id)}", v.getGlobalVisibleRect(r))
            assertTrue(
                "$tag ${nameOf(v.id)} inside screen 0..$screenW: $r",
                r.left >= 0 && r.right <= screenW
            )
            r
        }
        for (i in 1 until rects.size) {
            assertTrue("$tag no overlap", rects[i - 1].right <= rects[i].left)
        }

        shown.first().requestFocus()
        idle(100)
        val rightWalk = mutableListOf(focusedId())
        repeat(shown.size - 1) {
            pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue("focus on visible button in $tag", focused()?.isShown == true)
            rightWalk += focusedId()
        }
        assertEquals(
            "$tag RIGHT walk follows screen left-to-right",
            names(shown.map { it.id }),
            names(rightWalk)
        )
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("RIGHT at end stays", shown.last().id, focusedId())

        val leftWalk = mutableListOf(focusedId())
        repeat(shown.size - 1) {
            pressRemote(KeyEvent.KEYCODE_DPAD_LEFT)
            assertTrue("focus on visible button in $tag", focused()?.isShown == true)
            leftWalk += focusedId()
        }
        assertEquals(
            "$tag LEFT walk follows screen right-to-left",
            names(shown.map { it.id }.asReversed()),
            names(leftWalk)
        )

        println(
            "BAR-CHECK $tag screen=${screenW}x${app.resources.displayMetrics.heightPixels} " +
                "n=${shown.size} firstLeft=${rects.first().left} lastRight=${rects.last().right} " +
                "order=${names(shown.map { it.id }).joinToString(",")}"
        )
    }

    private fun checkAllVodCases(tag: String) {
        startVod(oneLang)
        checkBarMatchesVisualOrder(expectedDefaultVod(true), "$tag vod-sub")
        startVod(null)
        checkBarMatchesVisualOrder(expectedDefaultVod(false), "$tag vod-nosub")
        startLive()
        checkBarMatchesVisualOrder(
            listOf(R.id.button_play, R.id.button_dm_switch, R.id.button_live_settings),
            "$tag live"
        )
        startVod(oneLang)
        bar().setShown(true, *vodIds.toIntArray())
        idle(300)
        checkBarMatchesVisualOrder(vodIds, "$tag vod-all-16")
    }

    @Test
    fun allThreeCasesAndAllSixteenButtonsMatchScreenOrderAt1080p() {
        checkAllVodCases("1080p")
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-tvdpi")
    fun allCasesMatchScreenOrderAndFitOn720pTvdpi() {
        checkAllVodCases("720p-tvdpi")
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-land-mdpi")
    fun allCasesMatchScreenOrderAndFitOn720pMdpi() {
        checkAllVodCases("720p-mdpi")
    }
}
