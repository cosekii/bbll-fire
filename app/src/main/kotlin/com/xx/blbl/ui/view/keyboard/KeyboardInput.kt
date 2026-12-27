package com.xx.blbl.ui.view.keyboard

/** What the keys of the on-screen keyboard type. */
object KeyboardInput {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890"

    /** Center, top, left, right and bottom. */
    private val T9 = listOf(
        "01", "2BAC", "3EDF", "4HGI", "5KJL", "6NMO", "7QPRS", "8UTV", "9XWYZ"
    )

    fun alphabetKey(index: Int) = ALPHABET[index].toString()

    /** The choices of a T9 key, null where it has none. */
    fun t9Keys(index: Int) = Array(5) { T9[index].getOrNull(it)?.toString() }

    /** trim() alone would keep control characters. */
    @Suppress("TrimLambda")
    fun trimKey(text: String) = text.trim { it <= ' ' }
}
