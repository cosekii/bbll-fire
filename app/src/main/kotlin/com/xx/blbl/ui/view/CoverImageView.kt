package com.xx.blbl.ui.view

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView

/**
 * Fills its cover whatever the picture. ImageView lays out the whole page again for each picture of
 * another size, which took up to 11 ms while a list scrolled.
 */
class CoverImageView(context: Context, attributes: AttributeSet?) :
    AppCompatImageView(context, attributes) {
    private var changingPicture = false

    override fun setImageDrawable(picture: Drawable?) {
        changingPicture = true
        super.setImageDrawable(picture)
        changingPicture = false
    }

    override fun requestLayout() {
        if (!changingPicture) super.requestLayout()
    }
}
