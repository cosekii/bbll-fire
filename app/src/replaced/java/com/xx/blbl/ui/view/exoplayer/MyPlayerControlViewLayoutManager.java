package com.xx.blbl.ui.view.exoplayer;

import android.view.View;



/** Hide timeout and visibility, on top of Media3's published controller animations. */
public final class MyPlayerControlViewLayoutManager {
    private final MyPlayerControlView controls;
    private int savedTimeout;
    private boolean timeoutSuspended;

    public MyPlayerControlViewLayoutManager(MyPlayerControlView controls) {
        this.controls = controls;
    }

    public void hide() {
        controls.hide();
    }

    public void hideImmediately() {
        controls.hideImmediately();
    }

    public void show() {
        controls.show();
    }

    public boolean isFullyVisible() {
        return controls.isFullyVisible();
    }

    public boolean isAnimationEnabled() {
        return controls.isAnimationEnabled();
    }

    public void setAnimationEnabled(boolean enabled) {
        controls.setAnimationEnabled(enabled);
    }

    public boolean getShowButton(View view) {
        return view != null && view.getVisibility() == View.VISIBLE;
    }

    public void setShowButton(View view, boolean visible) {
        if (view != null) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public void removeHideCallbacks() {
        if (!timeoutSuspended) {
            savedTimeout = controls.getShowTimeoutMs();
            timeoutSuspended = true;
        }
        controls.setShowTimeoutMs(0);
    }

    public void resetHideCallbacks() {
        if (timeoutSuspended) {
            timeoutSuspended = false;
            controls.setShowTimeoutMs(savedTimeout);
        }
        if (controls.isVisible()) controls.show();
    }
}
