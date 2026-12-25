package com.xx.blbl.ui.dialog;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatDialog;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.request.target.DrawableImageViewTarget;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.request.transition.Transition;
import com.xx.blbl.R;
import com.xx.blbl.platform.ImageLoader;
import com.xx.blbl.platform.Look;

import java.util.List;

/** Full screen pictures. LEFT and RIGHT turn the page, CENTER enlarges a tall one to read it. */
final class PictureViewer extends AppCompatDialog {
    private final List<String> urls;
    private final ImageView whole, enlarged;
    private final ScrollView scroll;
    private final TextView caption;
    private int at;
    private boolean tall;

    PictureViewer(Context context, List<String> urls) {
        super(context, R.style.DialogTheme);
        this.urls = urls;
        whole = new ImageView(context);
        enlarged = new ImageView(context);
        enlarged.setAdjustViewBounds(true);
        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.addView(enlarged, new FrameLayout.LayoutParams(Look.px(1100), -2, Gravity.CENTER_HORIZONTAL));
        caption = new TextView(context);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(29));
        caption.setTextColor(Color.WHITE);
        // Always dark: it lies on the picture, whatever the theme.
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xB3000000);
        pill.setCornerRadius(Look.px(40));
        caption.setBackground(pill);
        caption.setPadding(Look.px(28), Look.px(12), Look.px(28), Look.px(12));
        FrameLayout screen = new FrameLayout(context);
        screen.setBackgroundColor(Color.BLACK);
        screen.addView(whole, new FrameLayout.LayoutParams(-1, -1));
        screen.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams bottom =
                new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottom.bottomMargin = Look.px(60);
        screen.addView(caption, bottom);
        setContentView(screen);
        getWindow().setLayout(-1, -1);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setOnKeyListener((dialog, key, event) -> event.getAction() == KeyEvent.ACTION_DOWN && press(key, event));
        turnTo(0);
    }

    private boolean press(int key, KeyEvent event) {
        boolean reading = scroll.getVisibility() == View.VISIBLE;
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                int next = at + (key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                if (next >= 0 && next < urls.size()) turnTo(next);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!reading) return false;
                caption.setVisibility(View.GONE);
                int step = scroll.getHeight() / 2;
                scroll.smoothScrollBy(0, key == KeyEvent.KEYCODE_DPAD_DOWN ? step : -step);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (event.getRepeatCount() > 0) return true;
                if (reading) turnTo(at);
                else if (tall) enlarge();
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (reading) turnTo(at);
                return reading;
            default:
                return false;
        }
    }

    private void turnTo(int page) {
        at = page;
        tall = false;
        scroll.setVisibility(View.GONE);
        Glide.with(enlarged).clear(enlarged);
        load(whole, ImageLoader.pictureRequest(urls.get(at)), Target.SIZE_ORIGINAL, picture -> {
            tall = picture.getIntrinsicHeight() > picture.getIntrinsicWidth() * 3 / 2;
            say(tall ? "按确定键放大" : "");
        });
    }

    private void enlarge() {
        // 4096 is the largest texture some old sticks can draw.
        load(enlarged, ImageLoader.tallPictureRequest(urls.get(at)), 4096, picture -> {
            scroll.scrollTo(0, 0);
            scroll.setVisibility(View.VISIBLE);
            say("上下键滚动，确定键还原");
        });
    }

    private interface Ready {
        void show(Drawable picture);
    }

    private void load(ImageView view, GlideUrl url, int size, Ready ready) {
        say("正在加载…");
        Glide.with(view).load(url).override(size).centerInside().into(new DrawableImageViewTarget(view) {
            @Override
            public void onResourceReady(Drawable picture, Transition<? super Drawable> transition) {
                super.onResourceReady(picture, transition);
                ready.show(picture);
            }

            @Override
            public void onLoadFailed(Drawable error) {
                super.onLoadFailed(error);
                say("图片加载失败");
            }
        });
    }

    private void say(String text) {
        String page = urls.size() > 1 ? (at + 1) + " / " + urls.size() : "";
        String line = (page + "  " + text).trim();
        caption.setText(line);
        caption.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
    }
}
