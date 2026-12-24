package com.xx.blbl.ui.view;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;

import androidx.viewpager.widget.ViewPager;

/**
 * Left and right stop at the edge of a page. ViewPager would turn the page there, and the focus
 * would stay behind on the old one and fall to the search button.
 */
public final class StayingViewPager extends ViewPager {
    private boolean handlingKey;

    public StayingViewPager(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    public boolean executeKeyEvent(KeyEvent event) {
        handlingKey = true;
        try {
            return super.executeKeyEvent(event);
        } finally {
            handlingKey = false;
        }
    }

    @Override
    public void setCurrentItem(int item, boolean smoothScroll) {
        if (!handlingKey) super.setCurrentItem(item, smoothScroll);
    }
}
