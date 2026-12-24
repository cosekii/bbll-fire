package com.xx.blbl.playback;

import android.content.Context;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.SystemClock;

import androidx.media3.common.Player;
import androidx.media3.common.util.Util;

/** Lets Alexa and Bluetooth remotes control the player for as long as it exists. */
public final class RemoteSession extends MediaSession.Callback implements Player.Listener {
    private static final long STEP_MS = 10_000;
    private final MediaSession session;
    private final Player player;
    private final Runnable next, previous;
    private long pausedAt = -1;

    public RemoteSession(Context context, Player player, Runnable next, Runnable previous) {
        this.player = player;
        this.next = next;
        this.previous = previous;
        session = new MediaSession(context, "BBLLFire");
        // Required before Android 8.
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(this);
        player.addListener(this);
        update();
        session.setActive(true);
    }

    public void release() {
        player.removeListener(this);
        session.release();
    }

    @Override
    public void onEvents(Player player, Player.Events events) {
        update();
    }

    private void update() {
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        if (player.isCurrentMediaItemSeekable())
            actions |= PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_FAST_FORWARD
                    | PlaybackState.ACTION_REWIND;
        int state = player.getPlayerError() != null ? PlaybackState.STATE_ERROR
                : player.getPlaybackState() == Player.STATE_IDLE ? PlaybackState.STATE_NONE
                : player.getPlaybackState() == Player.STATE_ENDED ? PlaybackState.STATE_STOPPED
                : !player.getPlayWhenReady() ? PlaybackState.STATE_PAUSED
                : player.getPlaybackState() == Player.STATE_BUFFERING ? PlaybackState.STATE_BUFFERING
                : PlaybackState.STATE_PLAYING;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(state, player.getCurrentPosition(),
                        player.isPlaying() ? player.getPlaybackParameters().speed : 0)
                .build());
    }

    @Override
    public void onPlay() {
        Util.handlePlayButtonAction(player);
    }

    @Override
    public void onPause() {
        if (player.getPlayWhenReady()) pausedAt = SystemClock.elapsedRealtime();
        player.pause();
    }

    /** Fire OS pauses the session itself just before Home hides the app. */
    public boolean justPaused() {
        return pausedAt >= 0 && SystemClock.elapsedRealtime() - pausedAt < 500;
    }

    @Override
    public void onStop() {
        player.pause();
    }

    @Override
    public void onSeekTo(long position) {
        if (!player.isCurrentMediaItemSeekable()) return;
        long end = player.getDuration();
        player.seekTo(Math.max(0, end > 0 ? Math.min(position, end) : position));
    }

    @Override
    public void onFastForward() {
        onSeekTo(player.getCurrentPosition() + STEP_MS);
    }

    @Override
    public void onRewind() {
        onSeekTo(player.getCurrentPosition() - STEP_MS);
    }

    @Override
    public void onSkipToNext() {
        next.run();
    }

    @Override
    public void onSkipToPrevious() {
        previous.run();
    }
}
