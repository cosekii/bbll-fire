package com.xx.blbl.ui.view;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;

import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;

/** Tabs that focus enters at the page on screen, and not at the tab nearest to the last focus. */
public final class PageTabLayout extends TabLayout {
    public PageTabLayout(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    private View selectedTab() {
        Tab tab = getTabAt(getSelectedTabPosition());
        return tab == null ? null : tab.view;
    }

    /** For a page that just appeared under the viewer, whose last focus is gone. */
    public void focusWhenShown() {
        post(
                () -> {
                    if (isShown()) requestFocus();
                });
    }

    /** From outside, the whole row is one target, however far away the selected tab is. */
    @Override
    public void addFocusables(ArrayList<View> views, int direction, int focusableMode) {
        if (hasFocus() || selectedTab() == null)
            super.addFocusables(views, direction, focusableMode);
        else views.add(this);
    }

    @Override
    protected boolean onRequestFocusInDescendants(int direction, Rect previous) {
        View tab = selectedTab();
        return tab != null && tab.requestFocus(direction)
                || super.onRequestFocusInDescendants(direction, previous);
    }

    /** Left and right stay in the row; past its end, the nearest view may be a card below. */
    @Override
    public View focusSearch(View focused, int direction) {
        View next = super.focusSearch(focused, direction);
        if (next == null || direction != FOCUS_LEFT && direction != FOCUS_RIGHT) return next;
        Rect row = new Rect(), target = new Rect();
        getGlobalVisibleRect(row);
        next.getGlobalVisibleRect(target);
        return target.top >= row.bottom ? null : next;
    }
}
