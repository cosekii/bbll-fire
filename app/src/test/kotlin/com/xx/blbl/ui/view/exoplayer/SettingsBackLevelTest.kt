package com.xx.blbl.ui.view.exoplayer

import android.app.Activity
import android.view.KeyEvent
import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.View
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.network.response.ChapterModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** BACK hierarchy of the settings subpages and returning to the row the viewer came from. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsBackLevelTest : PlayerViewTest() {
    private val activity: Activity
        get() = view.context as Activity

    private fun openMain() {
        play()
        view.showHideSettingView(true)
        idle(400)
    }

    private fun focusedRowPosition(): Int {
        val focused = view.findFocus() ?: return RecyclerView.NO_POSITION
        val row = generateSequence<View>(focused) { it.parent as? View }
            .firstOrNull { it.parent == list }
        return if (row == null) RecyclerView.NO_POSITION else list.getChildAdapterPosition(row)
    }

    private fun focusedInsideSettings(): Boolean {
        val focused = view.findFocus() ?: return false
        return generateSequence(focused) { it.parent as? View }.any { it == settings }
    }

    private fun go(direction: Int): Int {
        val from = checkNotNull(view.findFocus()) { "nothing focused in player" }
        val next = checkNotNull(from.focusSearch(direction)) {
            "focusSearch($direction) from $from found nothing"
        }
        next.requestFocus()
        idle(100)
        return focusedRowPosition()
    }

    private fun pressCode(code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        idle(100)
    }

    private fun chapters(): List<ChapterModel> =
        listOf(0 to "开场", 61 to "正片", 400 to "片尾").map { (from, name) ->
            json<ChapterModel>("""{"from":$from,"content":"$name"}""")
        }

    private fun subtitles(): List<SubtitleInfoModel> = listOf("中文", "English").map {
        json<SubtitleInfoModel>("""{"lan_doc":"$it"}""")
    }

    @Test
    fun chaptersFromBarButtonCloseOnFirstBackAndFocusTheButton() {
        play(300_000)
        view.setChapters(chapters())
        view.showController()
        idle(600)
        val opener = find<View>(R.id.button_chapters)
        assertTrue(opener.isShown && opener.requestFocus())
        opener.performClick()
        idle(400)
        assertTrue(settings.isShown)
        assertEquals(text(R.string.chapters), rows()[0])

        press(KEYCODE_BACK)
        idle(400)
        assertFalse("BACK1 from bar chapters must close the whole panel", settings.isShown)
        assertTrue("player bar must be visible after closing", controls.isShown)
        assertEquals("focus must return to the chapters button", R.id.button_chapters, focusedId())
    }

    @Test
    fun subtitlesFromBarButtonCloseOnFirstBackAndFocusTheButton() {
        play()
        view.setSubtitles(subtitles())
        view.showHideSubtitleButton(true)
        view.showController()
        idle(600)
        val opener = find<View>(R.id.button_subtitle)
        assertTrue(opener.isShown && opener.requestFocus())
        opener.performClick()
        idle(400)
        assertTrue(settings.isShown)
        assertEquals(text(R.string.subtitle), rows()[0])

        press(KEYCODE_BACK)
        idle(400)
        assertFalse("BACK1 from bar subtitles must close the whole panel", settings.isShown)
        assertTrue("player bar must be visible after closing", controls.isShown)
        assertEquals("focus must return to the subtitle button", R.id.button_subtitle, focusedId())
    }

    @Test
    fun viewButtonDownAndRightReturnToTheLastFocusedRow() {
        view.setVideoCodec(listOf(VideoCodecEnum.AVC, VideoCodecEnum.HEVC))
        openMain()
        assertEquals(1, focusedRowPosition())
        repeat(3) { go(View.FOCUS_DOWN) }
        assertEquals("moved three rows down from row 1", 4, focusedRowPosition())

        go(View.FOCUS_LEFT)
        assertEquals(R.id.view_button, focusedId())
        assertEquals("DOWN from view_button lost row 4", 4, goFromBack(View.FOCUS_DOWN))

        val back = settings.getChildAt(0)
        assertTrue(back.requestFocus())
        assertEquals("RIGHT from view_button lost row 4", 4, goFromBack(View.FOCUS_RIGHT))

        assertTrue(back.requestFocus())
        val next = checkNotNull(back.focusSearch(View.FOCUS_DOWN))
        assertTrue("back.focusSearch DOWN must reach row 4", isRow(next, 4))
    }

    private fun goFromBack(direction: Int): Int {
        val back = settings.getChildAt(0)
        assertTrue(back.requestFocus())
        val next = checkNotNull(back.focusSearch(direction))
        next.requestFocus()
        idle(100)
        return focusedRowPosition()
    }

    private fun isRow(view: View, position: Int): Boolean {
        val row = generateSequence(view) { it.parent as? View }
            .firstOrNull { it.parent == list }
        return row != null && list.getChildAdapterPosition(row) == position
    }

    @Test
    fun backFromMainSubpageReturnsToThatRowWithFocus() {
        view.setVideoCodec(listOf(VideoCodecEnum.AVC, VideoCodecEnum.HEVC))
        openMain()
        repeat(3) { go(View.FOCUS_DOWN) }
        assertEquals(4, focusedRowPosition())
        pressCode(KEYCODE_DPAD_CENTER)
        idle(400)
        assertEquals(text(R.string.video_codec), rows()[0])

        press(KEYCODE_BACK)
        idle(400)
        assertTrue(settings.isShown)
        assertEquals(text(R.string.setting), rows()[0])
        assertEquals("BACK from subpage must land on row 4, not row 1", 4, focusedRowPosition())
        settings.onBack()
        idle(400)
        assertFalse(settings.isShown)
    }

    @Test
    fun barSubpageShowsCloseIconAndKeepsFocusInside() {
        play()
        view.setSubtitles(subtitles())
        view.showHideSubtitleButton(true)
        view.showController()
        idle(600)
        val opener = find<View>(R.id.button_subtitle)
        assertTrue(opener.isShown && opener.requestFocus())
        opener.performClick()
        idle(400)
        val back = settings.getChildAt(0)
        val icon = back.findViewById<ImageView>(R.id.icon_back)
        assertEquals(
            "BACK closes directly from a bar subpage, so icon must be close",
            R.drawable.icon_close,
            shadowOf(icon.drawable).createdFromResId
        )
        assertTrue(back.requestFocus())
        val directions = listOf(View.FOCUS_UP, View.FOCUS_DOWN, View.FOCUS_LEFT, View.FOCUS_RIGHT)
        for (direction in directions) {
            val next = back.focusSearch(direction) ?: continue
            val inside = generateSequence(next) { it.parent as? View }.any { it == settings }
            assertTrue("direction $direction left settings: $next", inside)
        }
        assertTrue(focusedInsideSettings())
    }
}
