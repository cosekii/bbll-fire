package com.xx.blbl.ui.view.exoplayer;

import android.content.Context;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.media3.common.Player;

import com.xx.blbl.R;
import com.xx.blbl.platform.Look;

/** The time bar while LEFT and RIGHT skip through the video. Quick presses add up to one seek. */
final class SeekOverlay extends LinearLayout {
    private static final int SEEK_DELAY_MS = 420, SHOWN_MS = 900;
    private final MyPlayerView host;
    private final SeekPreviewView preview;
    private final TextView movedText, time;
    private final RoundTimeBar bar;
    private final Runnable commit = this::commit, hide = this::hide;
    private Player player;
    private int seconds = 10;
    private long target = -1, moved;
    private boolean seeking;

    SeekOverlay(Context context, MyPlayerView host, SeekPreviewView preview) {
        super(context);
        this.host = host;
        this.preview = preview;
        setOrientation(VERTICAL);
        setBackgroundResource(R.drawable.tv_player_scrim);
        setPadding(Look.px(80), Look.px(160), Look.px(80), Look.px(48));
        LayoutInflater.from(context).inflate(R.layout.view_seek_overlay, this, true);
        movedText = findViewById(R.id.seek_moved);
        time = findViewById(R.id.seek_time);
        bar = findViewById(R.id.seek_bar);
        setVisibility(GONE);
    }

    void setPlayer(Player player) {
        target = -1;
        removeCallbacks(commit);
        if (seeking) hide();
        this.player = player;
    }

    void setSeekSeconds(int seconds) {
        this.seconds = seconds;
    }

    boolean isSeeking() {
        return seeking;
    }

    /** The left third of the picture goes back and the right third goes forward. */
    void seek(float x, int repeat) {
        // Seeking a live stream would connect it again.
        if (player == null || player.getPlaybackState() == Player.STATE_IDLE
                || !player.isCurrentMediaItemSeekable()) return;
        long from = target >= 0 ? target : player.getCurrentPosition(), duration = player.getDuration();
        Boolean forward = PlayerUiLogic.seekDirection(
                player.getPlaybackState(), from, duration, host.getWidth(), x);
        if (forward == null && !seeking) return;
        if (!seeking) {
            seeking = true;
            moved = 0;
            host.setUseController(false);
            animate().cancel();
            setAlpha(1);
            preview.setAlpha(1);
            setVisibility(VISIBLE);
        }
        removeCallbacks(hide);
        postDelayed(hide, SHOWN_MS);
        // Held at either end of the video.
        if (forward == null) return;
        long step = PlayerUiLogic.skipStep(repeat, duration, seconds * 1000L);
        target = PlayerUiLogic.clampSeek(from + (forward ? step : -step), duration);
        if (forward ? moved < 0 : moved > 0) moved = 0;
        moved += target - from;
        long by = Math.round(Math.abs(moved) / 1000f);
        movedText.setText((forward ? "+" : "−")
                + (by < 60 ? by + " 秒" : PlayerUiLogic.formatSeconds(by)));
        time.setText(PlayerUiLogic.formatSeconds(target / 1000)
                + (duration > 0 ? " / " + PlayerUiLogic.formatSeconds(duration / 1000) : ""));
        bar.setDuration(duration);
        bar.setBufferedPosition(player.getBufferedPosition());
        bar.setPosition(target);
        preview.onScrubMove(bar, target);
        removeCallbacks(commit);
        postDelayed(commit, SEEK_DELAY_MS);
    }

    /** Seeks and leaves at once, for a key that does something else. */
    void finish() {
        commit();
        hide();
    }

    private void commit() {
        removeCallbacks(commit);
        if (player != null && target >= 0) player.seekTo(target);
        target = -1;
    }

    private void hide() {
        removeCallbacks(hide);
        seeking = false;
        host.setUseController(true);
        animate().alpha(0).setDuration(200)
                .setUpdateListener(fade -> preview.setAlpha(getAlpha()))
                .withEndAction(() -> {
                    setVisibility(GONE);
                    preview.end();
                });
    }
}
