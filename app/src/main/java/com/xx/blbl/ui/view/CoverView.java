package com.xx.blbl.ui.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;

import com.xx.blbl.R;
import com.xx.blbl.platform.Look;
import com.xx.blbl.platform.TvMotion;

/**
 * The picture of a card. Needs duplicateParentState: it grows while the card has focus. Grid
 * measurements never change. The tag "avatar" makes it round.
 */
public final class CoverView extends ConstraintLayout {
    private static final float SCALE = 1.08f;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean focused;

    public CoverView(Context context, AttributeSet attributes) {
        super(context, attributes);
        stroke.setStyle(Paint.Style.STROKE);
        TypedArray theme = context.obtainStyledAttributes(new int[] {R.attr.tvFocus});
        stroke.setColor(theme.getColor(0, Color.WHITE));
        theme.recycle();
        stroke.setStrokeWidth(Look.px(10));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                if (isAvatar()) outline.setOval(0, 0, view.getWidth(), view.getHeight());
                else outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Look.radius);
            }
        });
    }

    /** Only what reaches the corners is clipped: clipping the texts and icons too cost 1 ms a frame. */
    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        ViewOutlineProvider corners = new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int top = -view.getTop();
                if (isAvatar()) outline.setOval(0, 0, view.getWidth(), view.getHeight());
                else outline.setRoundRect(0, top, view.getWidth(), top + getHeight(), Look.radius);
            }
        };
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof TextView || child.getLayoutParams().width > 0) continue;
            child.setOutlineProvider(corners);
            child.setClipToOutline(true);
        }
    }

    private boolean isAvatar() {
        return "avatar".equals(getTag());
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // The list would cut the shadow off at the edges of the card.
        if (getParent().getParent() instanceof ViewGroup)
            ((ViewGroup) getParent().getParent()).setClipChildren(false);
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        boolean now = false;
        for (int state : getDrawableState()) now |= state == android.R.attr.state_focused;
        if (now == focused) return;
        focused = now;
        float scale = focused && Look.focus != Look.OUTLINE ? SCALE : 1f;
        float lift = focused && Look.focus == Look.SHADOW ? Look.px(28) : 0f;
        ViewGroup card = (ViewGroup) getParent();
        card.setTranslationZ(focused ? 1f : 0f);
        // The shadow falls on the page, not on the title.
        for (int i = 0; i < card.getChildCount(); i++)
            if (card.getChildAt(i) != this) card.getChildAt(i).setTranslationZ(lift > 0 ? lift + 1 : 0f);
        animate().cancel();
        animate().scaleX(scale).scaleY(scale).translationZ(lift)
                .setDuration(TvMotion.duration(300))
                .setInterpolator(TvMotion.SETTLE).start();
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (!focused || Look.focus != Look.OUTLINE) return;
        float r = isAvatar() ? getWidth() / 2f : Look.radius;
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), r, r, stroke);
    }
}
