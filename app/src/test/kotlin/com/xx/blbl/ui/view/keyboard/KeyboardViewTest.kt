package com.xx.blbl.ui.view.keyboard

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.ui.ScreenTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboard on the screen of the search page. */
class KeyboardViewTest : ScreenTest() {
    private val typed = mutableListOf<String>()
    private lateinit var view: KeyboardView

    private fun open() {
        view = KeyboardView(activity, null)
        view.setKeySelectListener(
            object : KeyboardView.KeySelectListener {
                override fun onCharacter(character: String) {
                    typed += character
                }

                override fun onDelete() {
                    typed += "delete"
                }

                override fun onClear() {
                    typed += "clear"
                }

                override fun onSearch() {
                    typed += "search"
                }
            }
        )
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        content.addView(view, FrameLayout.LayoutParams(600, 700))
        idle()
    }

    private fun all(id: Int): List<TextView> {
        val found = mutableListOf<TextView>()

        fun look(at: View) {
            if (at.id == id) found += at as TextView
            if (at is ViewGroup) for (i in 0 until at.childCount) look(at.getChildAt(i))
        }
        look(view)
        return found
    }

    private fun button(id: Int): TextView = view.findViewById(id)

    @Test
    fun typesOnTheAlphabet() {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        open()
        val keys = all(R.id.button_key_qwe)
        val letters = ('A'..'Z').map { "$it" } + ('1'..'9').map { "$it" } + "0"
        assertEquals(letters, keys.map { it.text.toString() })
        assertTrue(button(R.id.button_qwe).isSelected)
        keys[1].performClick()
        assertTrue(keys[1].isFocused)
        button(R.id.button_back).performClick()
        button(R.id.button_clear).performClick()
        button(R.id.button_search).performClick()
        assertEquals(listOf("B", "delete", "clear", "search"), typed)
        button(R.id.button_t9).performClick()
        assertEquals(9, all(R.id.button_key).size)
        assertTrue(preferences.getBoolean("isT9Keyboard", false))
        assertFalse(button(R.id.button_qwe).isSelected)
        button(R.id.button_qwe).performClick()
        assertFalse(preferences.getBoolean("isT9Keyboard", true))
    }

    private fun TextView.choices(): View = (parent as View).findViewById(R.id.view_select)

    @Test
    fun picksALetterOfAKey() {
        open()
        val key = all(R.id.button_key)[7]
        assertEquals("8\nTUV", key.text.toString())
        assertFalse(key.choices().isShown)
        key.requestFocus()
        key.performClick()
        val choices = key.choices()
        assertTrue(choices.isShown)
        assertEquals("", key.text.toString())
        val center = choices.findViewById<TextView>(R.id.button_center)
        assertTrue(center.isFocused)
        assertEquals("8", center.text.toString())
        assertEquals(View.INVISIBLE, choices.findViewById<View>(R.id.button_bottom).visibility)
        center.performClick()
        assertEquals(listOf("8"), typed)
        assertEquals("8\nTUV", key.text.toString())
        assertTrue(key.isFocused)

        key.performClick()
        choices.findViewById<View>(R.id.button_left).requestFocus()
        assertEquals(listOf("8", "T"), typed)
        assertFalse(choices.isShown)
        val nine = all(R.id.button_key)[8]
        nine.performClick()
        val z = nine.choices().findViewById<TextView>(R.id.button_bottom)
        assertEquals(View.VISIBLE to "Z", z.visibility to z.text.toString())
    }

    @Test
    fun backClosesTheChoices() {
        open()
        val key = all(R.id.button_key)[1]
        key.performClick()
        assertTrue(press(view, KeyEvent.KEYCODE_BACK))
        assertFalse(key.choices().isShown)
        assertFalse(press(view, KeyEvent.KEYCODE_BACK))
        press(view, KeyEvent.KEYCODE_DEL)
        press(view, KeyEvent.KEYCODE_DEL, KeyEvent.ACTION_UP)
        assertEquals(listOf("delete"), typed)
        view.setKeySelectListener(null)
        press(view, KeyEvent.KEYCODE_DEL)
        button(R.id.button_clear).performClick()
        assertEquals(listOf("delete"), typed)
    }
}
