package com.xx.blbl.ui.holder;

import android.content.Context;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.recyclerview.widget.RecyclerView.ViewHolder;

import com.xx.blbl.R;
import com.xx.blbl.model.episode.EpisodeModel;
import com.xx.blbl.model.series.EpisodesDetailModel;
import com.xx.blbl.model.video.VideoModel;
import com.xx.blbl.network.NetworkManager;
import com.xx.blbl.platform.AppServiceProvider;
import com.xx.blbl.platform.UiSupport;
import com.xx.blbl.state.AppState;
import com.xx.blbl.ui.MainActivity;
import com.xx.blbl.ui.adapter.ItemClickCallback;
import com.xx.blbl.ui.adapter.ItemFocusCallback;
import com.xx.blbl.ui.playback.PlaybackFragment;

import kotlin.LazyThreadSafetyMode;
import kotlin.jvm.internal.Intrinsics;

public final class SeriesDetailHeaderViewHolder extends ViewHolder {
    public static final /* synthetic */ int f15045K = 0;
    public boolean f15046G;
    public EpisodesDetailModel f15047H;
    public EpisodeModel f15048I;
    public long f15049J;
    public final View f15050a;
    public final Object f15051b;
    public final Object f15052c;
    public final AppCompatImageView d;
    public final AppCompatTextView e;
    public final AppCompatTextView f15053f;
    public final AppCompatTextView f15054p;
    public final AppCompatTextView f15055v;
    public final AppCompatImageView f15056w;
    public final AppCompatButton f15057x;
    public final AppCompatButton f15058y;
    public boolean f15059z;

    public SeriesDetailHeaderViewHolder(
            View view,
            ItemClickCallback onItemClickListener,
            final ItemFocusCallback onFocusListener) {
        super(view);
        Intrinsics.checkNotNullParameter(onItemClickListener, "onItemClickListener");
        Intrinsics.checkNotNullParameter(onFocusListener, "onFocusListener");
        this.f15050a = view;
        LazyThreadSafetyMode lazyThreadSafetyMode = LazyThreadSafetyMode.SYNCHRONIZED;
        this.f15051b = kotlin.LazyKt.lazy(lazyThreadSafetyMode, new AppServiceProvider(this, 20));
        this.f15052c = kotlin.LazyKt.lazy(lazyThreadSafetyMode, new AppServiceProvider(this, 21));
        View viewFindViewById = view.findViewById(R.id.image_cover);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById, "findViewById(...)");
        this.d = (AppCompatImageView) viewFindViewById;
        View viewFindViewById2 = view.findViewById(R.id.text_title);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById2, "findViewById(...)");
        this.e = (AppCompatTextView) viewFindViewById2;
        View viewFindViewById3 = view.findViewById(R.id.text_subtitle);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById3, "findViewById(...)");
        this.f15053f = (AppCompatTextView) viewFindViewById3;
        View viewFindViewById4 = view.findViewById(R.id.text_description);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById4, "findViewById(...)");
        this.f15054p = (AppCompatTextView) viewFindViewById4;
        View viewFindViewById5 = view.findViewById(R.id.text_watch_info);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById5, "findViewById(...)");
        this.f15055v = (AppCompatTextView) viewFindViewById5;
        View viewFindViewById6 = view.findViewById(R.id.image_top);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById6, "findViewById(...)");
        this.f15056w = (AppCompatImageView) viewFindViewById6;
        View viewFindViewById7 = view.findViewById(R.id.button_continue_watch);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById7, "findViewById(...)");
        AppCompatButton appCompatButton = (AppCompatButton) viewFindViewById7;
        this.f15057x = appCompatButton;
        View viewFindViewById8 = view.findViewById(R.id.button_follow_series);
        Intrinsics.checkNotNullExpressionValue(viewFindViewById8, "findViewById(...)");
        AppCompatButton appCompatButton2 = (AppCompatButton) viewFindViewById8;
        this.f15058y = appCompatButton2;
        appCompatButton.setTag("continueWatch");
        appCompatButton.setOnClickListener(button -> play(button.getContext()));
        appCompatButton2.setTag("followSeries");
        appCompatButton2.setOnClickListener(button -> toggleFollow());
        View.OnFocusChangeListener focus =
                (button, focused) ->
                        onFocusListener.onFocusChange(button, getBindingAdapterPosition(), focused);
        appCompatButton.setOnFocusChangeListener(focus);
        appCompatButton2.setOnFocusChangeListener(focus);
    }

    private void play(Context context) {
        if (f15048I == null || !(context instanceof MainActivity)) return;
        VideoModel video = new VideoModel();
        video.setTitle(f15048I.getLong_title());
        video.setPic(f15048I.getCover());
        video.setAid(f15048I.getAid());
        video.setBvid(f15048I.getBvid());
        video.setCid(f15048I.getCid());
        video.setPubdate(f15048I.getPub_time());
        video.setRedirect_url(f15048I.getShare_url());
        Bundle arguments = new Bundle();
        arguments.putSerializable("model", video);
        arguments.putLong("progress", f15049J * 1000);
        PlaybackFragment player = new PlaybackFragment();
        player.setArguments(arguments);
        ((MainActivity) context).showScreen(player, "videoPlayer");
    }

    private void toggleFollow() {
        if (f15046G) return;
        if (!((AppState) ((kotlin.Lazy) f15052c).getValue()).signedIn) {
            Context context = f15050a.getContext();
            UiSupport.toast(context, context.getString(R.string.need_sign_in));
            return;
        }
        if (f15047H == null) return;
        f15046G = true;
        NetworkManager network = (NetworkManager) ((kotlin.Lazy) f15051b).getValue();
        if (f15059z) {
            network.cancelFollowSeries(f15047H.getSeason_id(), new SeriesFollowCallback(this, 0));
        } else {
            network.followSeries(f15047H.getSeason_id(), new SeriesFollowCallback(this, 1));
        }
    }

    public static final void a(SeriesDetailHeaderViewHolder hVar) {
        EpisodesDetailModel episodesDetailModel = hVar.f15047H;
        boolean z7 = false;
        if (episodesDetailModel != null && episodesDetailModel.getType() == 1) {
            z7 = true;
        }
        boolean z8 = hVar.f15059z;
        AppCompatButton appCompatButton = hVar.f15058y;
        if (z8) {
            appCompatButton.setBackgroundResource(R.drawable.button_common_2);
            appCompatButton.setText(
                    appCompatButton
                            .getContext()
                            .getString(
                                    z7 ? R.string.followed_animation : R.string.followed_series));
        } else {
            appCompatButton.setBackgroundResource(R.drawable.button_common);
            appCompatButton.setText(
                    appCompatButton
                            .getContext()
                            .getString(z7 ? R.string.follow_animation : R.string.follow_series));
        }
    }
}
