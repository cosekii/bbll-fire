package com.xx.blbl.ui.view.exoplayer

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.media3.common.Player
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.ui.DanmakuPlayer
import com.kuaishou.akdanmaku.utils.DanmakuTimer
import com.xx.blbl.R
import com.xx.blbl.model.video.quality.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify

/** Buttons, texts, touch and danmaku of the player view. */
class PlayerControlsTest : PlayerViewTest() {
    private fun click(id: Int) = find<View>(id).performClick()

    private fun tap(x: Float) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            view.onTouchEvent(MotionEvent.obtain(now, now, action, x, 500f, 0))
        }
        idle(50)
    }

    @Test
    fun eachButtonTellsThePage() {
        play()
        val actions = mapOf(
            R.id.button_choose_episode to 0,
            R.id.button_up_info to 1,
            R.id.button_more to 2,
            R.id.button_related to 3,
            R.id.button_restart to 5,
            R.id.button_comments to 6,
            R.id.text_title to -1
        )
        for ((button, action) in actions) {
            click(button)
            verify(buttons).onButtonClick(action)
        }
        click(R.id.button_previous)
        verify(buttons).onPrevious()
        click(R.id.button_next)
        verify(buttons).onNext()
        click(R.id.button_rewind)
        verify(fake.player).seekBack()
        click(R.id.button_fast_forward)
        verify(fake.player).seekForward()
    }

    @Test
    fun repeatsOneVideo() {
        play()
        click(R.id.button_repeat)
        assertEquals(Player.REPEAT_MODE_ONE, fake.repeatMode)
        assertEquals(R.drawable.icon_loop_one_play, picture(R.id.button_repeat))
        click(R.id.button_repeat)
        assertEquals(Player.REPEAT_MODE_OFF, fake.repeatMode)
        assertEquals(R.drawable.icon_order_all_play, picture(R.id.button_repeat))
        fake.repeatMode = Player.REPEAT_MODE_ONE
        changed()
        assertEquals(R.drawable.icon_loop_one_play, picture(R.id.button_repeat))
    }

    @Test
    fun repeatButtonSaysWhatPressingDoesAndCentresCaption() {
        play()
        view.showController()
        idle(500)
        val button = find<View>(R.id.button_repeat)
        val caption = find<TextView>(R.id.tv_player_action_text)
        assertEquals("单集循环", button.contentDescription.toString())
        assertTrue(button.requestFocus())
        idle(300)
        assertEquals("单集循环", caption.text.toString())
        assertCaptionCentredUnder(R.id.button_repeat)

        caption.translationX = 0f
        button.performClick()
        assertEquals("取消循环", button.contentDescription.toString())
        assertEquals("取消循环", caption.text.toString())
        idle(100)
        assertCaptionCentredUnder(R.id.button_repeat)
        assertTrue(caption.translationX > 0f)

        button.performClick()
        assertEquals("单集循环", button.contentDescription.toString())
        assertEquals("单集循环", caption.text.toString())
        idle(100)
        assertCaptionCentredUnder(R.id.button_repeat)

        fake.repeatMode = Player.REPEAT_MODE_ONE
        changed()
        assertEquals("取消循环", button.contentDescription.toString())
        assertEquals("取消循环", caption.text.toString())
        idle(100)
        assertCaptionCentredUnder(R.id.button_repeat)
    }

    @Test
    fun danmakuButtonSaysWhatPressingDoesAndCentresCaption() {
        preferences.edit().putInt("dmSwitch", 1).commit()
        view = createView()
        play()
        view.showHideDmSwitchButton(true)
        view.showController()
        idle(500)
        val button = find<View>(R.id.button_dm_switch)
        val caption = find<TextView>(R.id.tv_player_action_text)
        assertEquals("关闭弹幕", button.contentDescription.toString())
        assertTrue(button.requestFocus())
        idle(300)
        assertEquals("关闭弹幕", caption.text.toString())
        assertCaptionCentredUnder(R.id.button_dm_switch)

        caption.translationX = 0f
        button.performClick()
        assertEquals(0, preferences.getInt("dmSwitch", -1))
        assertEquals("打开弹幕", button.contentDescription.toString())
        assertEquals("打开弹幕", caption.text.toString())
        idle(100)
        assertCaptionCentredUnder(R.id.button_dm_switch)
        assertTrue(caption.translationX > 0f)

        button.performClick()
        assertEquals("关闭弹幕", button.contentDescription.toString())
        assertEquals("关闭弹幕", caption.text.toString())
        idle(100)
        assertCaptionCentredUnder(R.id.button_dm_switch)

        settings.dmEnableClick()
        assertEquals("打开弹幕", button.contentDescription.toString())
    }

    @Test
    fun danmakuButtonStartsWithSavedSwitchLabel() {
        preferences.edit().putInt("dmSwitch", 0).commit()
        view = createView()
        assertEquals("打开弹幕", find<View>(R.id.button_dm_switch).contentDescription.toString())
    }

    private fun leftInControls(v: View): Int {
        var x = 0
        var current: View? = v
        while (current != null && current !== controls) {
            x += current.left
            current = current.parent as? View
        }
        return x
    }

    private fun assertCaptionCentredUnder(id: Int) {
        val button = find<View>(id)
        val caption = find<View>(R.id.tv_player_action_text)
        assertTrue(caption.width > 0)
        assertEquals(
            leftInControls(button) + button.width / 2f,
            leftInControls(caption) + caption.translationX + caption.width / 2f,
            2f
        )
    }

    @Test
    fun thePlayButtonFollowsThePlayer() {
        play()
        assertEquals(R.drawable.icon_pause, picture(R.id.button_play))
        assertEquals(text(R.string.pause), find<View>(R.id.button_play).contentDescription)
        view.showController()
        idle(500)
        find<View>(R.id.button_play).requestFocus()
        assertEquals(text(R.string.pause), textOf(R.id.tv_player_action_text))
        click(R.id.button_play)
        changed()
        assertEquals(R.drawable.icon_play, picture(R.id.button_play))
        assertEquals(text(R.string.play), textOf(R.id.tv_player_action_text))
        fake.playWhenReady = true
        fake.state = Player.STATE_ENDED
        changed()
        assertEquals(R.drawable.icon_play, picture(R.id.button_play))
    }

    @Test
    fun namesTheFocusedButtonUnderIt() {
        play()
        view.showController()
        idle(500)
        val caption = find<View>(R.id.tv_player_action_text)
        val names = listOf(R.id.button_next, R.id.exo_settings).map {
            find<View>(it).requestFocus()
            idle()
            val focused = find<View>(it)
            assertEquals(focused.contentDescription, textOf(R.id.tv_player_action_text))
            caption.translationX
        }
        assertNotEquals(names[0], names[1])
        assertTrue(names[1] > names[0])
    }

    @Test
    fun showsWhatItPlays() {
        view.setTitle("title")
        view.setSubTitle("sub")
        assertEquals("title", textOf(R.id.text_title))
        assertEquals("sub", textOf(R.id.text_sub_title))
        view.selectQuality(null)
        assertEquals("1.0×", textOf(R.id.tv_player_summary))
        view.selectQuality(VideoQuality.Q1080P)
        play()
        assertEquals("${VideoQuality.Q1080P.showName} · 1.0×", textOf(R.id.tv_player_summary))
        fake.player.setPlaybackSpeed(1.25f)
        changed()
        assertEquals("${VideoQuality.Q1080P.showName} · 1.25×", textOf(R.id.tv_player_summary))
        view.showHideLiveSettingButton(true)
        assertEquals(VideoQuality.Q1080P.showName, textOf(R.id.tv_player_summary))
    }

    @Test
    fun showsAndHidesTheButtons() {
        play()
        view.showController()
        idle(500)
        val switches = mapOf<(Boolean) -> Unit, List<Int>>(
            view::showHideNextPrevious to listOf(R.id.button_previous, R.id.button_next),
            view::showHideFfRe to listOf(R.id.button_rewind, R.id.button_fast_forward),
            view::showHideActionButton to listOf(R.id.button_more, R.id.button_comments),
            view::showHideDmSwitchButton to listOf(R.id.button_dm_switch),
            view::showHideEpisodeButton to listOf(R.id.button_choose_episode),
            view::showHideRelatedButton to listOf(R.id.button_related),
            view::showHideRepeatButton to listOf(R.id.button_repeat),
            view::showHideSubtitleButton to listOf(R.id.button_subtitle),
            view::showSettingButton to listOf(R.id.exo_settings),
            view::setShowHideOwnerInfo to listOf(R.id.button_up_info),
            view::showHideLiveSettingButton to listOf(R.id.button_live_settings)
        )
        for (shown in listOf(true, false)) {
            for ((switch, ids) in switches) {
                switch(shown)
                assertEquals(ids.map { shown }, ids.map(::shows))
            }
        }
        assertTrue(shows(R.id.button_restart) && shows(R.id.exo_progress))
        view.showHideLiveSettingButton(true)
        val video = listOf(R.id.button_restart, R.id.exo_progress, R.id.exo_time)
        assertEquals(video.map { false }, video.map(::shows))
    }

    @Test
    fun aTapShowsAndHidesTheControls() {
        play()
        tap(900f)
        idle(500)
        assertTrue(controls.isShown)
        tap(900f)
        idle(1000)
        assertFalse(controls.isShown)
    }

    @Test
    fun aDoubleTapSkips() {
        play()
        repeat(2) { tap(1800f) }
        assertEquals("+10 秒", textOf(R.id.seek_moved))
        tap(1800f)
        assertEquals("+20 秒", textOf(R.id.seek_moved))
        idle(1500)
        assertEquals(80_000L, fake.position)
        repeat(2) { tap(960f) }
        idle(500)
        assertEquals(80_000L, fake.position)
    }

    @Test
    fun waitsUntilThereIsAPictureOrAnError() {
        val waiting = find<View>(androidx.media3.ui.R.id.exo_buffering)
        view.showWaiting()
        idle()
        assertEquals(View.VISIBLE, waiting.visibility)
        view.setCustomErrorMessage("broken")
        assertEquals(View.GONE, waiting.visibility)
        assertEquals("broken", textOf(androidx.media3.ui.R.id.exo_error_message))
        view.showWaiting()
        view.setCustomErrorMessage(null)
        idle()
        assertEquals(View.GONE, waiting.visibility)
        assertFalse(shows(androidx.media3.ui.R.id.exo_error_message))
    }

    @Test
    fun describesWhatATapDoes() {
        assertEquals(text(androidx.media3.ui.R.string.exo_controls_show), view.contentDescription)
        play()
        view.showController()
        idle(500)
        assertEquals(text(androidx.media3.ui.R.string.exo_controls_hide), view.contentDescription)
    }

    @Test
    fun tellsWhenTheControlsComeAndGo() {
        val seen = mutableListOf<Int>()
        view.setControllerVisibilityListener(
            MyPlayerView.ControllerVisibilityListener { seen += it }
        )
        play()
        view.showController()
        idle(500)
        view.hideController()
        idle(1000)
        assertEquals(View.VISIBLE, seen.first())
        assertEquals(View.GONE, seen.last())
    }

    @Test
    fun backOnlyHidesTheControlsAsLongAsTheyShow() {
        play()
        for (tenths in 0..80) {
            view.showController()
            idle(tenths * 100L)
            val shown = view.appController.isShown
            assertEquals("after $tenths tenths", shown, view.hideControllerOnBack())
            assertFalse("a second BACK leaves", view.hideControllerOnBack())
            idle(1000)
            assertFalse(view.appController.isShown)
        }
    }

    @Test
    fun danmakuFollowsTheVideo() {
        view.initDmPlayer()
        play()
        val engine = engines().single()
        verify(engine, org.mockito.Mockito.atLeastOnce())
            .start(org.mockito.ArgumentMatchers.any())
        val comments = listOf(DanmakuItemData(1, 0, "a", 1, 25, 0))
        view.updateDmData(comments)
        verify(engine).updateData(comments)
        view.addOneDm(comments[0])
        verify(engine).send(comments[0])
        val from = position(1000)
        fake.each { onPositionDiscontinuity(from, position(90_000), 1) }
        verify(engine).seekTo(90_000)
        fake.player.setPlaybackSpeed(1.5f)
        verify(engine).updatePlaySpeed(1.5f)
        assertEquals("倍速 1.5x", rows()[2].replace(text(R.string.playSpeed), "倍速"))
        fake.playWhenReady = false
        clearInvocations(engine)
        fake.each { onIsPlayingChanged(false) }
        verify(engine).pause()
        view.onResume()
        fake.playWhenReady = true
        view.onResume()
        verify(engine).start(org.mockito.ArgumentMatchers.any())
        view.onPause()
        verify(engine, org.mockito.Mockito.times(2)).pause()
        view.destroy()
        verify(engine).release()
        assertNull(view.player)
        view.addOneDm(comments[0])
        verify(engine, org.mockito.Mockito.never()).send(comments[0])
    }

    @Test
    fun hidesDanmakuAtTheTopButNotOnesOwn() {
        view.initDmPlayer()
        play()
        val engine = engines().single()
        val used = ArgumentCaptor.forClass(DanmakuConfig::class.java)
        verify(engine, org.mockito.Mockito.atLeastOnce()).start(used.capture())
        val filter = used.value.dataFilter.single()

        fun hidden(mode: Int, style: Int): Boolean {
            val line = DanmakuItemData(1, 0, "a", mode, 25, 0, 0, style)
            return filter.filter(DanmakuItem(line, engine), DanmakuTimer(), used.value)
        }
        val own = DanmakuItemData.DANMAKU_STYLE_SELF_SEND
        for (mode in listOf(
            DanmakuItemData.DANMAKU_MODE_CENTER_TOP,
            DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM
        )) {
            assertTrue(hidden(mode, DanmakuItemData.DANMAKU_STYLE_NONE))
            assertFalse(hidden(mode, own))
        }
    }

    @Test
    fun pausedDanmakuStopDrawingUntilSomethingChanges() {
        view.initDmPlayer()
        play()
        val drawnOn = DanmakuPlayer::class.java.getDeclaredField("danmakuView")
            .apply { isAccessible = true }
        val engine = engines().single()

        fun drawing(afterMs: Long) = idle(afterMs).let { drawnOn.get(engine) != null }
        assertTrue(drawing(5_000))
        view.pauseDm()
        assertTrue(drawing(100))
        assertFalse(drawing(5_000))
        view.seekDmTo(1_000)
        assertTrue(drawing(100))
        assertFalse(drawing(5_000))
        view.startDm()
        assertTrue(drawing(5_000))
    }

    @Test
    fun switchingDanmakuOnShowsWhatCameMeanwhile() {
        preferences.edit().putInt("dmSwitch", 0).commit()
        view = createView()
        view.initDmPlayer()
        play()
        val comments = listOf(DanmakuItemData(1, 0, "a", 1, 25, 0))
        view.updateDmData(comments)
        assertEquals(emptyList<Any>(), engines())
        assertEquals(R.drawable.icon_dm_disable, picture(R.id.button_dm_switch))
        click(R.id.button_dm_switch)
        assertEquals(1, preferences.getInt("dmSwitch", -1))
        assertEquals(R.drawable.icon_dm_enable, picture(R.id.button_dm_switch))
        val engine = engines().single()
        verify(engine).updateData(comments)
        verify(engine).seekTo(60_000)
        verify(engine).start(org.mockito.ArgumentMatchers.any())
        click(R.id.button_dm_switch)
        assertEquals(0, preferences.getInt("dmSwitch", -1))
        verify(engine).release()
        view.initDmPlayer()
        click(R.id.button_dm_switch)
        verify(engines().last()).updateData(emptyList())
    }

    @Test
    fun switchesPlayers() {
        play()
        val other = com.xx.blbl.playback.FakePlayer()
        view.player = other.player
        assertEquals(other.player, view.player)
        fake.position = 5
        fake.each { onPlaybackStateChanged(Player.STATE_ENDED) }
        view.player = null
        view.showController()
        assertNull(view.player)
    }

    private fun position(at: Long) = Player.PositionInfo(null, 0, null, null, 0, at, at, -1, -1)

    @Test
    fun pressingWithoutAListenerDoesNothing() {
        view.setOnVideoSettingChangeListener(null)
        click(R.id.button_next)
        click(R.id.button_more)
        click(R.id.button_repeat)
        assertEquals(emptyList<Any>(), calls(mock(Player::class.java), "seekTo"))
    }
}
