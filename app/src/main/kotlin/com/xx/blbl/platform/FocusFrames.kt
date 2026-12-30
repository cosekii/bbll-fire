package com.xx.blbl.platform

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup

/** Where a view is laid out in its window, without the growth of a focused button. */
internal fun View.frame() = Rect(0, 0, width, height).also {
    (rootView as? ViewGroup)?.offsetDescendantRectToMyCoords(this, it)
}

/** The one of [cards] right below this button, or else the first. */
internal fun View.cardBelow(cards: List<View>): View? {
    val center = frame().centerX()
    return cards.firstOrNull { card -> card.frame().let { center in it.left..it.right } }
        ?: cards.firstOrNull()
}
