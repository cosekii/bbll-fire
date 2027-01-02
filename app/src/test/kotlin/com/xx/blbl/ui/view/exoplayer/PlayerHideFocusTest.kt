package com.xx.blbl.ui.view.exoplayer

import android.view.View
import com.xx.blbl.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where focus lands when the control bar hides. */
class PlayerHideFocusTest : PlayerViewTest() {
    private fun focusChaptersButton(): View {
        view.setChapters(listOf(json("""{"from":30,"content":"正片"}""")))
        view.showController()
        idle(500)
        val button = view.findViewById<View>(R.id.button_chapters)
        assertTrue(button.requestFocus())
        assertTrue(button.isFocused)
        return button
    }

    @Test
    fun requestFocusDuringHideGoesToPictureAndStaysAfterBarIsGone() {
        play()
        focusChaptersButton()
        view.hideController()
        assertTrue("still inside the hide animation", view.appController.isVisible)

        view.requestFocus()

        assertFalse("bar must not take focus while hiding", view.appController.hasFocus())
        assertTrue("focus on the picture", view.isFocused)
        idle(2000)
        assertFalse(view.appController.isVisible)
        assertFalse("hidden bar holds no focus", view.appController.hasFocus())
        assertTrue("focus still on the picture after the bar is gone", view.isFocused)
    }

    @Test
    fun barButtonsTakeFocusAgainAfterShowController() {
        play()
        val button = focusChaptersButton()
        view.hideController()
        view.requestFocus()

        button.requestFocus()
        assertFalse("a button of a hiding bar cannot take focus directly either", button.isFocused)

        view.showController()
        assertTrue("bar button takes focus again once shown", button.requestFocus())
        assertTrue(button.isFocused)
    }

    @Test
    fun hideControllerMovesExistingBarFocusToPicture() {
        play()
        focusChaptersButton()
        assertTrue(view.hideControllerOnBack())
        assertTrue("BACK hiding the bar hands focus straight to the picture", view.isFocused)
        idle(2000)
        assertFalse(view.appController.isVisible)
        assertTrue("focus stays on the picture", view.isFocused)
    }

    @Test
    fun hideWhenFocusIsAlreadyOnPictureKeepsPictureFocus() {
        play()
        view.showController()
        assertTrue(view.requestFocus())
        view.hideController()
        view.hideController()
        assertTrue(view.isFocused)
        idle(2000)
        assertFalse(view.appController.isVisible)
        assertTrue(view.isFocused)
    }
}
