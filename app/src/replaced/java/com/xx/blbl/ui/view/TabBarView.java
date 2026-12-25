package com.xx.blbl.ui.view;

import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import androidx.appcompat.widget.AppCompatImageView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.xx.blbl.R;

import java.util.ArrayList;
import java.util.List;

/** The top bar: six tabs, where home has one item for each of its pages, then account and settings. */
public final class TabBarView extends FrameLayout implements View.OnClickListener {
    public interface OnTabClick {
        void onTabSelected(int position);

        void onHomePage(int page);
    }

    public interface ActionListener {
        void onSettings();

        /** Signed-in hosts show account actions; signed-out hosts show login. */
        void onAccount(boolean signedIn);
    }

    private final List<View> tabs = new ArrayList<>(), homePages = new ArrayList<>();
    private final AppCompatImageView settings, avatar;
    private int selected, homePage;
    private OnTabClick onTabClick;
    private ActionListener actionListener;
    private boolean signedIn;
    private String avatarUrl = "", userAgent = "Mozilla/5.0";

    public TabBarView(Context context) {
        this(context, null);
    }

    public TabBarView(Context context, AttributeSet attributes) {
        super(context, attributes);
        View.inflate(context, R.layout.view_tab_bar, this);
        for (int id :
                new int[] {
                    R.id.button_home,
                    R.id.button_category,
                    R.id.button_dynamic,
                    R.id.button_live,
                    R.id.button_me,
                    R.id.button_search
                }) {
            View button = findViewById(id);
            tabs.add(button);
            button.setOnClickListener(this);
        }
        for (int id :
                new int[] {
                    R.id.button_home,
                    R.id.button_home_hot,
                    R.id.button_home_series,
                    R.id.button_home_movie
                }) {
            View button = findViewById(id);
            homePages.add(button);
            button.setOnClickListener(this);
        }
        settings = findViewById(R.id.button_setting);
        settings.setOnClickListener(this);
        avatar = findViewById(R.id.image_avatar);
        avatar.setOnClickListener(this);
        a(0);
        c();
    }

    /**
     * Original selection entry point; positions 0..5 correspond to
     * home/category/dynamic/live/me/search.
     */
    public void a(int position) {
        selected = position;
        showSelection();
    }

    /** The home page on screen, or the one that home will open with. */
    public void setHomePage(int page) {
        homePage = page;
        showSelection();
    }

    private View selectedItem() {
        return selected == 0 ? homePages.get(homePage) : tabs.get(selected);
    }

    private void showSelection() {
        for (View tab : tabs) tab.setSelected(false);
        for (View page : homePages) page.setSelected(false);
        selectedItem().setSelected(true);
    }

    /** Coming from the content, focus lands on the current tab and not on the nearest one. */
    public boolean focusSelected() {
        return isShown() && selectedItem().requestFocusFromTouch();
    }

    /** Refresh the latest host-supplied account/avatar snapshot. */
    public void c() {
        if (!signedIn) {
            com.xx.blbl.platform.ImageLoader.loadDefaultAvatar(avatar);
        } else if (!TextUtils.isEmpty(avatarUrl)) {
            String url = avatarUrl.startsWith("http") ? avatarUrl : "https:" + avatarUrl;
            if (!url.startsWith("https")) url = url.replace("http", "https");
            url += "@96w_96h_1c_1s.webp";
            GlideUrl image =
                    new GlideUrl(
                            url,
                            new LazyHeaders.Builder()
                                    .addHeader("Referer", "https://www.bilibili.com/")
                                    .addHeader("User-Agent", userAgent)
                                    .build());
            Glide.with(this)
                    .load(image)
                    .placeholder(R.mipmap.default_avatar)
                    .circleCrop()
                    .into(avatar);
        }
    }

    public void setAccount(boolean signedIn, String avatarUrl, String userAgent) {
        this.signedIn = signedIn;
        this.avatarUrl = avatarUrl == null ? "" : avatarUrl;
        if (userAgent != null) this.userAgent = userAgent;
        c();
    }

    @Override
    public void onClick(View view) {
        int page = homePages.indexOf(view), position = tabs.indexOf(view);
        if (page >= 0) {
            if (onTabClick != null) onTabClick.onHomePage(page);
        } else if (position >= 0) {
            a(position);
            if (onTabClick != null) onTabClick.onTabSelected(position);
        } else if (view == settings && actionListener != null) actionListener.onSettings();
        else if (view == avatar && actionListener != null) actionListener.onAccount(signedIn);
    }

    public OnTabClick getOnTabClick() {
        return onTabClick;
    }

    public void setOnTabClick(OnTabClick listener) {
        onTabClick = listener;
    }

    public void setActionListener(ActionListener listener) {
        actionListener = listener;
    }
}
