package com.xx.blbl.playback

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Where focus goes when the related videos row closes, by way of opening and closing. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class RelatedReturnTest : PageTest() {
    private fun startReal() {
        open(Bundle().apply { putSerializable("model", video()) }, useFakeView = false)
        state.startPosition = 0
        state.onPlayInfo(playInfo())
        idle(50)
        if (asked("getVideoDetail").isNotEmpty()) {
            answer(
                "getVideoDetail",
                json<BaseResponse<VideoDetailModel>>(
                    """{"code":0,"data":{"Related":[{"aid":7,"cid":71},{"aid":8,"cid":88}]}}"""
                )
            )
        }
        fake.ready()
        idle(500)
        val items = listOf(video(7, 71), video(8, 88))
        state.related = items
        page.relatedAdapter?.replaceItems(items)
        idle(200)
    }

    private fun key(code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        idle(500)
    }

    private fun relatedView(): View = find(R.id.view_related)

    private fun button(view: ViewGroup, id: Int): View = view.findViewById(id)

    private fun focusButton(view: MyPlayerView, id: Int): View {
        val origin = button(view.appController, id)
        view.showHideRelatedButton(true)
        assertTrue("button $id shown", origin.isShown)
        assertTrue("button $id takes focus", origin.requestFocus())
        idle(100)
        assertTrue("button $id is focused", origin.isFocused)
        return origin
    }

    @Test
    fun backFromRelatedButtonReturnsFocusToRelatedButton() {
        startReal()
        val view = checkNotNull(page.playerView)
        view.showController()
        idle(500)
        val origin = focusButton(view, R.id.button_related)

        assertTrue(origin.performClick())
        idle(500)
        assertTrue(relatedView().isVisible)
        assertFalse(view.appController.isShown)

        key(KeyEvent.KEYCODE_BACK)

        assertFalse(relatedView().isVisible)
        assertTrue("control bar shown after related closes", view.appController.isShown)
        assertTrue("focus returns to related button", origin.isFocused)
        assertTrue(page.isAdded)
    }

    @Test
    fun backFromDownShortcutReturnsFocusToOriginButton() {
        startReal()
        val view = checkNotNull(page.playerView)
        view.showController()
        idle(500)
        val origin = focusButton(view, R.id.button_comments)

        view.showHideRelatedButton(true)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("DOWN on a bar button opens related", relatedView().isVisible)

        key(KeyEvent.KEYCODE_BACK)

        assertFalse(relatedView().isVisible)
        assertTrue(view.appController.isShown)
        assertTrue("focus returns to the button DOWN was pressed on", origin.isFocused)
        assertTrue(page.isAdded)
    }

    @Test
    fun backWhenOriginButtonHiddenFallsBackToPlayButton() {
        startReal()
        val view = checkNotNull(page.playerView)
        view.showController()
        idle(500)
        val origin = focusButton(view, R.id.button_related)
        assertTrue(origin.performClick())
        idle(500)
        assertTrue(relatedView().isVisible)

        view.showHideRelatedButton(false)
        key(KeyEvent.KEYCODE_BACK)

        assertFalse(relatedView().isVisible)
        assertTrue(view.appController.isShown)
        assertTrue(button(view.appController, R.id.button_play).isFocused)
    }

    @Test
    fun clickingRelatedCardSwitchesVideoWithoutReturningToOldOrigin() {
        startReal()
        val view = checkNotNull(page.playerView)
        view.showController()
        idle(500)
        val origin = focusButton(view, R.id.button_related)
        assertTrue(origin.performClick())
        idle(500)
        assertTrue(relatedView().isVisible)

        val list = find<RecyclerView>(R.id.recyclerViewRelated)
        val card = checkNotNull(list.findViewHolderForAdapterPosition(1)).itemView
        card.findViewById<View>(R.id.click_view).performClick()
        idle(500)

        assertEquals(8L, state.video?.aid)
        assertFalse(relatedView().isVisible)
        assertFalse("does not jump back to the old related button", origin.isFocused)
    }
}
