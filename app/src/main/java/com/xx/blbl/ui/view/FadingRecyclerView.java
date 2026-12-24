package com.xx.blbl.ui.view;

import com.xx.blbl.platform.Look;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Rows that scroll out at the top fade instead of being cut. The fading edge of View starts below
 * the padding, where the rows of a list with clipToPadding=false have already passed.
 */
public final class FadingRecyclerView extends RecyclerView {
    private static final int LENGTH = 72;
    private final Paint erase = new Paint();
    private final Matrix size = new Matrix();

    public FadingRecyclerView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        erase.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        erase.setShader(new LinearGradient(0, 0, 0, 1, 0xFF000000, 0, Shader.TileMode.CLAMP));
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int length = fadeLength();
        if (length == 0) {
            super.dispatchDraw(canvas);
            return;
        }
        int save = canvas.save();
        canvas.clipRect(0, length, getWidth(), getHeight());
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);
        // Only this strip needs a layer.
        save = canvas.saveLayer(0, 0, getWidth(), length, null);
        super.dispatchDraw(canvas);
        size.setScale(1, length);
        erase.getShader().setLocalMatrix(size);
        canvas.drawRect(0, 0, getWidth(), length, erase);
        canvas.restoreToCount(save);
    }

    /** Grows with the part that is cut off, and never reaches into the next row. */
    private int fadeLength() {
        for (int i = 0; i < getChildCount(); i++) {
            View row = getChildAt(i);
            if (row.getTop() < 0 && row.getBottom() > 0)
                return Math.min(Look.px(LENGTH), Math.min(-row.getTop(), row.getBottom()));
        }
        return 0;
    }
}
