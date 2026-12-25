package com.xx.blbl.ui.view;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatImageView;

/**
 * Fills its cover whatever the picture. ImageView lays out the whole page again for each picture of
 * another size, which took up to 11 ms while a list scrolled.
 */
public final class CoverImageView extends AppCompatImageView {
    private boolean changingPicture;

    public CoverImageView(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    public void setImageDrawable(Drawable picture) {
        changingPicture = true;
        super.setImageDrawable(picture);
        changingPicture = false;
    }

    @Override
    public void requestLayout() {
        if (!changingPicture) super.requestLayout();
    }
}
