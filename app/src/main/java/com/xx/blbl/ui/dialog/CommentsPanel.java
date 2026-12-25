package com.xx.blbl.ui.dialog;

import com.xx.blbl.platform.RequestMessages;
import com.xx.blbl.platform.Look;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.DrawableImageViewTarget;
import com.bumptech.glide.request.transition.Transition;
import com.xx.blbl.platform.Toasts;
import com.xx.blbl.AppController;
import com.xx.blbl.R;
import com.xx.blbl.model.interaction.CommentPage;
import com.xx.blbl.model.interaction.CommentPage.Comment;
import com.xx.blbl.network.ApiFailure;
import com.xx.blbl.network.NetResultCallback;
import com.xx.blbl.network.response.BaseBaseResponse;
import com.xx.blbl.network.response.BaseResponse;
import com.xx.blbl.platform.DisplayFormat;
import com.xx.blbl.platform.ImageLoader;
import com.xx.blbl.platform.LongPress;

import java.util.ArrayList;
import java.util.List;

/** Comments beside the running video. CENTER opens replies or pictures, holding it likes. */
public final class CommentsPanel extends AppCompatDialog {
    private static final int BY_TIME = 0;
    private static final int BY_LIKES = 1;

    private final long aid;
    private final List<Comment> shown = new ArrayList<>();
    private final Rows rows = new Rows();
    private TextView header;
    private RecyclerView list;
    /** The comment whose replies are open, or null. */
    private Comment root;
    private List<Comment> before;
    private CharSequence beforeTitle;
    private int beforePosition;
    private int beforePage;
    private boolean beforeEnd;
    private int order = BY_LIKES;
    private int page;
    private boolean loading;
    private boolean end;
    private int request;

    public CommentsPanel(Context context, long aid) {
        super(context, R.style.DialogTheme);
        com.xx.blbl.platform.Look.apply(getContext());
        this.aid = aid;
    }

    private TextView text(int size, int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Look.px(size));
        view.setTextColor(color);
        return view;
    }

    @Override
    protected void onCreate(Bundle state) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(getContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.tv_panel_bg);
        panel.setPadding(Look.px(18), Look.px(18), Look.px(18), 0);
        panel.setClipToOutline(true);
        header = text(32, Color.WHITE);
        header.setFocusable(true);
        header.setTextColor(androidx.appcompat.content.res.AppCompatResources.getColorStateList(getContext(), R.color.tv_on_dark));
        header.setBackgroundResource(R.drawable.tv_setting_row);
        header.setPadding(Look.px(24), Look.px(16), Look.px(24), Look.px(16));
        header.setOnClickListener(view -> {
            if (root != null) closeReplies();
            else {
                // The first page failed: the same order again.
                if (page > 0) order = order == BY_LIKES ? BY_TIME : BY_LIKES;
                restart();
            }
        });
        panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
        list = new RecyclerView(getContext());
        com.xx.blbl.platform.RecyclerFocus.catchUpIn(this);
        com.xx.blbl.ui.view.WrapContentGirdLayoutManager layout =
                new com.xx.blbl.ui.view.WrapContentGirdLayoutManager(getContext(), 1);
        layout.downAtEnd = this::load;
        list.setLayoutManager(layout);
        list.setAdapter(rows);
        list.setItemAnimator(null);
        list.setPadding(0, 0, 0, Look.px(18));
        list.setClipToPadding(false);
        // An empty list would take the focus and turn grey.
        list.setFocusable(false);
        LongPress.onRows(list, this::like);
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(panel);
        Window window = getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setLayout(Look.px(760), -1);
        window.getDecorView().setPadding(0, Look.px(40), Look.px(40), Look.px(40));
        window.setGravity(Gravity.END);
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        header.requestFocus();
        restart();
    }

    @Override
    public void onBackPressed() {
        if (root != null) closeReplies();
        else super.onBackPressed();
    }

    private void restart() {
        shown.clear();
        if (root != null) shown.add(root);
        rows.notifyDataSetChanged();
        page = 0;
        end = false;
        loading = false;
        load();
    }

    private void title(CommentPage.Page counts) {
        String count = counts == null ? "" : " " + DisplayFormat.f(Math.max(counts.count, counts.acount));
        header.setText(root != null ? "‹ 回复" + count
                : "评论" + count + "　" + (order == BY_LIKES ? "最热" : "最新") + " ⇄");
    }

    private void load() {
        if (loading || end) return;
        loading = true;
        if (page == 0) title(null);
        int ticket = ++request;
        AppController.network().comments(aid, root == null ? 0 : root.rpid, order, page + 1,
                new NetResultCallback<BaseResponse<CommentPage>>() {
                    @Override
                    public void onResponse(BaseResponse<CommentPage> response) {
                        CommentPage data = response == null ? null : response.getData();
                        Throwable failure = data == null ? ApiFailure.fromResponse(response) : null;
                        list.post(() -> loaded(ticket, data, failure));
                    }

                    @Override
                    public void onFailure(Throwable error) {
                        list.post(() -> loaded(ticket, null, error));
                    }
                });
    }

    private void loaded(int ticket, CommentPage data, Throwable failure) {
        if (ticket != request || !isShowing()) return;
        loading = false;
        if (data == null) {
            String message = "评论加载失败：" + RequestMessages.error(getContext(), failure);
            if (page == 0) header.setText(message + (root == null ? "\n按确定键重新加载" : ""));
            // DOWN on the last comment tries again.
            else Toasts.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
            return;
        }
        List<Comment> more = data.comments();
        end = more.isEmpty();
        page++;
        if (page == 1) {
            title(data.page);
            // Bilibili sends signed-out viewers nothing in this order.
            if (end && root == null) header.setText(order == BY_TIME && !AppController.state().signedIn
                    ? "登录后才能看最新评论，按确定键看最热"
                    : "还没有评论，或 UP 主关闭了评论区");
        }
        int start = shown.size();
        shown.addAll(more);
        rows.notifyItemRangeInserted(start, more.size());
    }

    private void open(int position) {
        Comment comment = shown.get(position);
        // A comment without replies still opens, to show text the list cut short.
        if (root == null && (comment.rcount > 0 || comment.pictures().isEmpty())) {
            before = new ArrayList<>(shown);
            beforeTitle = header.getText();
            beforePosition = position;
            beforePage = page;
            beforeEnd = end;
            root = comment;
            header.requestFocus();
            restart();
        } else if (!comment.pictures().isEmpty()) showPictures(comment.pictures());
    }

    private void closeReplies() {
        root = null;
        request++;
        loading = false;
        page = beforePage;
        end = beforeEnd;
        shown.clear();
        shown.addAll(before);
        header.setText(beforeTitle);
        rows.notifyDataSetChanged();
        list.scrollToPosition(beforePosition);
        list.post(() -> {
            RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(beforePosition);
            if (row != null) row.itemView.requestFocus();
        });
    }

    private boolean like(int position) {
        Comment comment = shown.get(position);
        int wanted = comment.action == 1 ? 0 : 1;
        AppController.network().postForm(
                new String[] {"x/v2/reply/action", "type", "1", "oid", String.valueOf(aid),
                        "rpid", String.valueOf(comment.rpid), "action", String.valueOf(wanted)},
                new NetResultCallback<BaseBaseResponse>() {
                    @Override
                    public void onResponse(BaseBaseResponse response) {
                        done(ApiFailure.fromResponse(response));
                    }

                    @Override
                    public void onFailure(Throwable error) {
                        done(error);
                    }

                    private void done(Throwable error) {
                        list.post(() -> {
                            if (error != null) {
                                Toasts.makeText(getContext(), "点赞失败：" + RequestMessages.error(getContext(), error),
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                            comment.like += wanted - comment.action;
                            comment.action = wanted;
                            int at = shown.indexOf(comment);
                            if (at >= 0) rows.notifyItemChanged(at, "like");
                        });
                    }
                });
        return true;
    }

    private void showPictures(List<String> urls) {
        ImageView image = new ImageView(getContext());
        TextView caption = text(29, Color.WHITE);
        // Always dark: it lies on the picture, whatever the theme.
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xB3000000);
        pill.setCornerRadius(Look.px(40));
        caption.setBackground(pill);
        caption.setPadding(Look.px(28), Look.px(12), Look.px(28), Look.px(12));
        FrameLayout screen = new FrameLayout(getContext());
        screen.setBackgroundColor(Color.BLACK);
        screen.addView(image, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottom.bottomMargin = Look.px(60);
        screen.addView(caption, bottom);
        AppCompatDialog viewer = new AppCompatDialog(getContext(), R.style.DialogTheme);
        viewer.setContentView(screen);
        viewer.getWindow().setLayout(-1, -1);
        viewer.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        int[] at = {0};
        Runnable show = () -> {
            String page = urls.size() > 1 ? (at[0] + 1) + " / " + urls.size() : "";
            caption.setVisibility(View.VISIBLE);
            caption.setText((page + "  正在加载…").trim());
            Glide.with(image).load(ImageLoader.pictureRequest(urls.get(at[0]))).fitCenter()
                    .into(new DrawableImageViewTarget(image) {
                        @Override
                        public void onResourceReady(Drawable picture, Transition<? super Drawable> transition) {
                            super.onResourceReady(picture, transition);
                            caption.setText(page);
                            caption.setVisibility(page.isEmpty() ? View.GONE : View.VISIBLE);
                        }

                        @Override
                        public void onLoadFailed(Drawable error) {
                            super.onLoadFailed(error);
                            caption.setText((page + "  图片加载失败").trim());
                        }
                    });
        };
        viewer.setOnKeyListener((dialog, key, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            int step = key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
            if (step == 0 || at[0] + step < 0 || at[0] + step >= urls.size()) return false;
            at[0] += step;
            show.run();
            return true;
        });
        viewer.show();
        show.run();
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final ImageView avatar;
        final TextView name;
        final TextView message;
        final TextView numbers;

        Row(LinearLayout view, ImageView avatar, TextView name, TextView message, TextView numbers) {
            super(view);
            this.avatar = avatar;
            this.name = name;
            this.message = message;
            this.numbers = numbers;
        }
    }

    private final class Rows extends RecyclerView.Adapter<Row> {
        @Override
        public Row onCreateViewHolder(ViewGroup parent, int type) {
            LinearLayout row = new LinearLayout(getContext());
            row.setPadding(Look.px(24), Look.px(18), Look.px(24), Look.px(18));
            row.setFocusable(true);
            row.setBackgroundResource(R.drawable.tv_setting_row);
            RecyclerView.LayoutParams bounds = new RecyclerView.LayoutParams(-1, -2);
            bounds.topMargin = Look.px(14);
            row.setLayoutParams(bounds);
            ImageView avatar = new ImageView(getContext());
            row.addView(avatar, new LinearLayout.LayoutParams(Look.px(60), Look.px(60)));
            LinearLayout column = new LinearLayout(getContext());
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(Look.px(18), 0, 0, 0);
            TextView name = text(24, Color.WHITE);
            TextView message = text(29, Color.WHITE);
            TextView numbers = text(23, Color.WHITE);
            for (TextView part : new TextView[] {name, message, numbers}) {
                part.setDuplicateParentStateEnabled(true);
                part.setTextColor(androidx.appcompat.content.res.AppCompatResources.getColorStateList(getContext(),
                        part == message ? R.color.tv_on_dark : R.color.tv_on_dark_sub));
            }
            column.setDuplicateParentStateEnabled(true);
            message.setPadding(0, Look.px(8), 0, Look.px(8));
            column.addView(name);
            column.addView(message);
            column.addView(numbers);
            row.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
            Row holder = new Row(row, avatar, name, message, numbers);
            row.setOnClickListener(view -> {
                int position = holder.getBindingAdapterPosition();
                if (position >= 0) open(position);
            });
            return holder;
        }

        @Override
        public void onBindViewHolder(Row row, int position) {
            Comment comment = shown.get(position);
            boolean avatar = comment.member != null && !TextUtils.isEmpty(comment.member.avatar);
            if (avatar) ImageLoader.loadAvatar(comment.member.avatar, row.avatar, true);
            else ImageLoader.loadDefaultAvatar(row.avatar);
            int level = comment.member == null || comment.member.level_info == null
                    ? 0 : comment.member.level_info.current_level;
            row.name.setText((comment.pinned ? "置顶 · " : "") + comment.name() + "  LV" + level);
            EmoteText.set(row.message, comment.text(), comment.emotes());
            // Replies show the whole text; the list stays scannable.
            row.message.setMaxLines(root == null ? 6 : Integer.MAX_VALUE);
            row.message.setEllipsize(root == null ? TextUtils.TruncateAt.END : null);
            int pictures = comment.pictures().size();
            row.numbers.setText(DisplayFormat.relative(comment.ctime, System.currentTimeMillis())
                    + "　" + (comment.action == 1 ? "已赞 " : "赞 ") + DisplayFormat.f(comment.like)
                    + (comment.rcount > 0 ? "　回复 " + comment.rcount : "")
                    + (pictures > 0 ? "　图片 " + pictures : ""));
            if (position >= shown.size() - 5) list.post(CommentsPanel.this::load);
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }
}
