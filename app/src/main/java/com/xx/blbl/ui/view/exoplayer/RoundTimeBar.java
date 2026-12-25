package com.xx.blbl.ui.view.exoplayer;

import com.xx.blbl.platform.Look;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;

import androidx.media3.ui.DefaultTimeBar;
import androidx.media3.ui.TimeBar;

import com.xx.blbl.R;

/** Media3's time bar with round ends, as wide as the view; seeking stays Media3's. */
public final class RoundTimeBar extends DefaultTimeBar {
    private static final int HEIGHT = 8, FOCUSED_HEIGHT = 12, KNOB = 9, FOCUSED_KNOB = 15;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int playedColor;
    private long position, buffered, duration, scrub = -1, step = 10_000;

    public RoundTimeBar(Context context, AttributeSet attributes) {
        super(context, attributes);
        TypedArray values =
                context.obtainStyledAttributes(attributes, new int[] {R.attr.played_color});
        playedColor = values.getColor(0, Color.WHITE);
        values.recycle();
        // The thicker bar and larger knob show the focus; the system would add a grey box.
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        addListener(
                new TimeBar.OnScrubListener() {
                    @Override
                    public void onScrubStart(TimeBar bar, long at) {
                        scrub = at;
                    }

                    @Override
                    public void onScrubMove(TimeBar bar, long at) {
                        scrub = at;
                    }

                    @Override
                    public void onScrubStop(TimeBar bar, long at, boolean canceled) {
                        scrub = -1;
                        if (!canceled) position = at;
                    }
                });
    }

    @Override
    public void setPosition(long position) {
        this.position = position;
        super.setPosition(position);
    }

    @Override
    public void setBufferedPosition(long buffered) {
        this.buffered = buffered;
        super.setBufferedPosition(buffered);
    }

    @Override
    public void setDuration(long duration) {
        this.duration = duration;
        super.setDuration(duration);
    }

    long position() {
        return position;
    }

    public void setSeekSeconds(int seconds) {
        step = seconds * 1000L;
    }

    /** Media3 would move by a twentieth of the video: six minutes in a film. */
    @Override
    public boolean onKeyDown(int key, android.view.KeyEvent event) {
        setKeyTimeIncrement(PlayerUiLogic.timeBarStep(event.getRepeatCount(), duration, step));
        return super.onKeyDown(key, event);
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect from) {
        super.onFocusChanged(focused, direction, from);
        invalidate();
    }

    @Override
    public void onDraw(Canvas canvas) {
        float half = Look.px(isFocused() ? FOCUSED_HEIGHT : HEIGHT) / 2f, middle = getHeight() / 2f;
        float played = x(scrub >= 0 ? scrub : position);
        bar(canvas, getWidth(), middle, half, 0x40FFFFFF);
        bar(canvas, x(buffered), middle, half, 0x59FFFFFF);
        bar(canvas, played, middle, half, playedColor);
        float knob = Look.px(isFocused() ? FOCUSED_KNOB : KNOB);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(
                Math.max(knob, Math.min(played, getWidth() - knob)), middle, knob, paint);
    }

    float x(long at) {
        return duration <= 0 ? 0 : getWidth() * Math.max(0f, Math.min(1f, at / (float) duration));
    }

    private void bar(Canvas canvas, float end, float middle, float half, int color) {
        if (end <= 0) return;
        paint.setColor(color);
        canvas.drawRoundRect(0, middle - half, Math.max(end, 2 * half), middle + half, half, half, paint);
    }
}
