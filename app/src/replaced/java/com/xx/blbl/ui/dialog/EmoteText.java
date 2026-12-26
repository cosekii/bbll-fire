package com.xx.blbl.ui.dialog;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.xx.blbl.model.interaction.CommentPage.Emote;
import com.xx.blbl.platform.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Shows Bilibili's emotes, "[大哭]" in the text, as pictures. One that fails to load stays text. */
final class EmoteText {
    private EmoteText() {}

    static void set(TextView view, String message, Map<String, Emote> emotes) {
        SpannableStringBuilder text = new SpannableStringBuilder(message);
        // The row may show another comment by the time a picture arrives.
        view.setTag(text);
        for (Map.Entry<String, Emote> emote : emotes.entrySet()) {
            List<Picture> spans = new ArrayList<>();
            for (int at = message.indexOf(emote.getKey()); at >= 0;
                    at = message.indexOf(emote.getKey(), at + emote.getKey().length())) {
                Picture span = new Picture(emote.getValue().large() ? 2.4f : 1.35f);
                text.setSpan(span, at, at + emote.getKey().length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spans.add(span);
            }
            if (!spans.isEmpty()) load(view, text, spans, emote.getValue().url);
        }
        view.setText(text);
    }

    private static void load(TextView view, SpannableStringBuilder text, List<Picture> spans, String url) {
        Glide.with(view).asBitmap().load(ImageLoader.emoteRequest(url)).into(new CustomTarget<Bitmap>() {
            @Override
            public void onResourceReady(@NonNull Bitmap bitmap, @Nullable Transition<? super Bitmap> transition) {
                for (Picture span : spans) span.bitmap = bitmap;
                if (view.getTag() == text) view.invalidate();
            }

            @Override
            public void onLoadFailed(@Nullable Drawable error) {
                for (Picture span : spans) text.removeSpan(span);
                if (view.getTag() == text) view.setText(text);
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                for (Picture span : spans) span.bitmap = null;
            }
        });
    }

    private static final class Picture extends ReplacementSpan {
        private final float scale;
        private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF box = new RectF();
        Bitmap bitmap;

        Picture(float scale) {
            this.scale = scale;
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end,
                @Nullable Paint.FontMetricsInt line) {
            int size = Math.round(paint.getTextSize() * scale);
            if (line != null) {
                paint.getFontMetricsInt(line);
                int extra = Math.max(0, size - (line.descent - line.ascent));
                line.ascent -= extra / 2;
                line.descent += extra - extra / 2;
                line.top = Math.min(line.top, line.ascent);
                line.bottom = Math.max(line.bottom, line.descent);
            }
            return size;
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x,
                int top, int y, int bottom, @NonNull Paint paint) {
            if (bitmap == null) return;
            float size = paint.getTextSize() * scale;
            float middle = y + (paint.ascent() + paint.descent()) / 2;
            box.set(x, middle - size / 2, x + size, middle + size / 2);
            canvas.drawBitmap(bitmap, null, box, smooth);
        }
    }
}
