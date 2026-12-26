package com.xx.blbl.ui.view.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardInputTest {
    private val letters = ('A'..'Z') + ('1'..'9') + '0'

    @Test
    fun bothKeyboardsTypeEveryLetter() {
        assertEquals(letters, letters.indices.map { KeyboardInput.alphabetKey(it).single() })
        val keys = (0..8).flatMap { KeyboardInput.t9Keys(it).filterNotNull() }
        assertEquals(letters.map { it.toString() }.sorted(), keys.sorted())
    }

    @Test
    fun removesControlCharactersAround() {
        val texts = mapOf(
            " A " to "A",
            " \t\n\r" to "",
            "\u0000你好\u001f" to "你好",
            "\u00a0A\u00a0" to "\u00a0A\u00a0",
            " A B " to "A B"
        )
        for ((typed, text) in texts) assertEquals(text, KeyboardInput.trimKey(typed))
    }
}
