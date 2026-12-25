package com.xx.blbl.ui.adapter;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.xx.blbl.R;
import com.xx.blbl.model.episode.EpisodeModel;
import com.xx.blbl.model.series.UgcEpisodeModel;
import com.xx.blbl.model.video.VideoPvModel;
import com.xx.blbl.ui.holder.EpisodeChoiceViewHolder;

import java.util.List;

/** The episodes of a series, the parts of a video, or the videos of a collection, numbered. */
public final class EpisodeListAdapter extends RecyclerView.Adapter<EpisodeChoiceViewHolder> {
    private final List<?> entries;
    private final ItemClickCallback click;
    private int current;

    public EpisodeListAdapter(List<?> entries, int current, ItemClickCallback click) {
        this.entries = entries;
        this.current = current;
        this.click = click;
    }

    private void choose(View view, int position) {
        click.onClick(view, position);
        int old = current;
        current = position;
        notifyItemChanged(old);
        notifyItemChanged(position);
    }

    private static String title(Object entry) {
        if (entry instanceof VideoPvModel) return ((VideoPvModel) entry).getPart();
        if (entry instanceof UgcEpisodeModel) return ((UgcEpisodeModel) entry).getTitle();
        EpisodeModel episode = (EpisodeModel) entry;
        return TextUtils.isEmpty(episode.getBadge())
                ? episode.getLong_title()
                : "(" + episode.getBadge() + ")" + episode.getLong_title();
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    @Override
    public void onBindViewHolder(@NonNull EpisodeChoiceViewHolder holder, int position) {
        boolean playing = position == current;
        holder.f14382a.setVisibility(playing ? View.VISIBLE : View.GONE);
        // Its own view, so that the number stays while a long title scrolls.
        holder.number.setText(entries.size() == 1 ? "" : (position + 1) + "、");
        holder.f14383b.setText(title(entries.get(position)));
        holder.f14384c.setSelected(playing);
    }

    @NonNull
    @Override
    public EpisodeChoiceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        EpisodeChoiceViewHolder holder = new EpisodeChoiceViewHolder(
                LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.cell_episode_list, parent, false),
                this::choose);
        View.OnFocusChangeListener select = holder.f14384c.getOnFocusChangeListener();
        holder.f14384c.setOnFocusChangeListener((view, focused) -> {
            // Deselect first: TextView only stops a marquee while it is still in marquee mode.
            select.onFocusChange(view, focused);
            holder.f14383b.setEllipsize(
                    focused ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
        });
        return holder;
    }
}
