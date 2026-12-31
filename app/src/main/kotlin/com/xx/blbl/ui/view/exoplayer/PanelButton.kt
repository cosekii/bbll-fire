package com.xx.blbl.ui.view.exoplayer

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import androidx.core.content.ContextCompat
import com.xx.blbl.R

/**
 * A close button straight on the picture: panel material, since clear glass vanishes on
 * white.
 */
internal fun roundButton(context: Context): Drawable = StateListDrawable().apply {
    addState(
        intArrayOf(android.R.attr.state_focused),
        ContextCompat.getDrawable(context, R.drawable.tv_player_button)
    )
    addState(intArrayOf(), ContextCompat.getDrawable(context, R.drawable.tv_panel_bg))
}
