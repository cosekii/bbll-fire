package com.xx.blbl.ui.playback;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.Player;

import com.xx.blbl.platform.Toasts;
import com.xx.blbl.cast.CastReceiver;
import com.xx.blbl.cast.CastRequest;
import com.xx.blbl.ui.MainActivity;
import com.xx.blbl.ui.search.ClassicSearchFragment;

/** Lets the phone's cast controls drive the normal playback screen. */
public final class CastPlayback implements CastReceiver.Player {
    /** Videos that phones lined up; they play before anything else. Main thread only. */
    private static final java.util.ArrayList<CastRequest> QUEUE = new java.util.ArrayList<>();

    private final MainActivity activity;

    public CastPlayback(MainActivity activity) {
        this.activity = activity;
    }

    private PlaybackFragment current() {
        return (PlaybackFragment) activity.fragments().findFragmentByTag("videoPlayer");
    }

    @Override
    public void castPlay(CastRequest request) {
        if (activity.fragments().isStateSaved()) {
            activity.wake(() -> castPlay(request));
            return;
        }
        castStop();
        Bundle args = new Bundle();
        args.putSerializable("model", request.toVideo());
        args.putLong("progress", request.startMs);
        args.putInt("startEpisode", request.part);
        args.putBoolean("resume", request.resume);
        args.putBoolean("anyPart", request.anyPart);
        PlaybackFragment player = new PlaybackFragment();
        player.setArguments(args);
        activity.showScreen(player, "videoPlayer");
        toast("收到手机投放");
    }

    /** Starts the next video from phones, if there is one. */
    public static boolean playQueued(MainActivity activity) {
        if (QUEUE.isEmpty() || activity == null || activity.fragments().isStateSaved()) return false;
        CastRequest next = QUEUE.remove(0);
        // The player that asks for it is about to be closed.
        activity.getWindow().getDecorView().post(() -> new CastPlayback(activity).castPlay(next));
        return true;
    }

    @Override
    public void queue(CastRequest request) {
        // A video sent a moment ago may still be on its way to the screen.
        if (!activity.fragments().isStateSaved())
            activity.fragments().executePendingTransactions();
        if (current() == null) {
            castPlay(request);
            return;
        }
        QUEUE.add(request);
        toast("手机加入队列：" + label(request));
    }

    private static String label(CastRequest request) {
        return !request.title.isEmpty() ? request.title
                : !request.bvid.isEmpty() ? request.bvid
                : request.episode > 0 ? "ep" + request.episode
                : request.season > 0 ? "ss" + request.season
                : request.room > 0 ? "直播间 " + request.room : "av" + request.aid;
    }

    @Override
    public void remote(String command, String value) {
        if (command.equals("drop") || command.equals("jump")) {
            int index = Integer.parseInt(value);
            if (index < 0 || index >= QUEUE.size()) return;
            CastRequest chosen = QUEUE.remove(index);
            if (command.equals("jump")) castPlay(chosen);
            return;
        }
        PlaybackFragment screen = current();
        if (screen == null || screen.playerView == null) return;
        switch (command) {
            case "play":
                castPause(false);
                break;
            case "pause":
                castPause(true);
                break;
            case "seek":
                castSeek(Math.max(0, Long.parseLong(value)));
                break;
            case "skip":
                if (screen.player != null)
                    castSeek(Math.max(0, screen.player.getCurrentPosition() + Long.parseLong(value)));
                break;
            case "next":
                screen.coordinator.playNext(true);
                break;
            case "previous":
                screen.coordinator.playEpisode(screen.coordinator.adjacentEpisode(-1));
                break;
            case "stop":
                castStop();
                break;
            case "quality":
                PlaybackFragment.T(screen, Integer.parseInt(value));
                break;
            case "speed":
                float speed = Float.parseFloat(value);
                if (!(speed >= .25f && speed <= 4)) throw new IllegalArgumentException("speed");
                screen.playerView.settings().getOnPlayerSettingInnerChange()
                        .onPlaybackSpeedChange(speed);
                break;
            case "danmaku":
                screen.playerView.settings().dmEnableClick();
                break;
            default:
                throw new IllegalArgumentException("command");
        }
    }

    @Override
    public org.json.JSONObject remoteState() {
        try {
            org.json.JSONObject json = new org.json.JSONObject();
            org.json.JSONArray waiting = new org.json.JSONArray();
            for (CastRequest request : QUEUE) waiting.put(label(request));
            json.put("queue", waiting);
            CastReceiver.Status status = castStatus();
            json.put("state", status.state).put("position", status.positionMs)
                    .put("duration", status.durationMs);
            PlaybackFragment screen = current();
            if (screen == null || screen.playerView == null) return json;
            com.xx.blbl.model.video.VideoModel video = screen.coordinator.video;
            if (video != null) {
                json.put("title", video.getTitle()).put("cover", video.getPic())
                        .put("bvid", video.getBvid());
                if (video.getOwner() != null) json.put("owner", video.getOwner().getName());
            }
            com.xx.blbl.ui.view.exoplayer.MyPlayerSettingView settings =
                    screen.playerView.settings();
            org.json.JSONArray qualities = new org.json.JSONArray();
            for (Object quality : screen.coordinator.f12265H)
                qualities.put(((com.xx.blbl.model.video.quality.VideoQuality) quality).getShowName());
            json.put("live", screen.coordinator.f12278V == 2).put("qualities", qualities)
                    .put("danmaku", settings.getDmEnable()).put("speed", settings.getCurrentSpeed());
            if (settings.getCurrentVideoQuality() != null)
                json.put("quality", settings.getCurrentVideoQuality().getShowName());
            return json;
        } catch (org.json.JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override
    public boolean inScreensaver() {
        return activity.inScreensaver();
    }

    @Override
    public void castUnsupported() {
        toast("投屏内容里没有视频编号，无法播放");
    }

    @Override
    public void phoneText(String text) {
        if (activity.fragments().isStateSaved()) return;
        View focus = activity.getCurrentFocus();
        if (focus instanceof EditText) {
            ((EditText) focus).setText(text);
            ((EditText) focus).setSelection(((EditText) focus).length());
            return;
        }
        Bundle args = new Bundle();
        args.putString("keyword", text);
        ClassicSearchFragment search = new ClassicSearchFragment();
        search.setArguments(args);
        activity.showScreen(search, "search");
    }

    private void toast(String text) {
        Toasts.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void castPause(boolean pause) {
        PlaybackFragment screen = current();
        if (screen == null) return;
        if (screen.loaded()) screen.player.setPlayWhenReady(!pause);
        else if (!pause) screen.retry();
    }

    @Override
    public void castSeek(long positionMs) {
        PlaybackFragment screen = current();
        if (screen != null && screen.player != null && screen.player.isCurrentMediaItemSeekable())
            screen.player.seekTo(positionMs);
    }

    @Override
    public void castStop() {
        PlaybackFragment screen = current();
        if (screen == null || activity.fragments().isStateSaved()) return;
        // Only leave the player when it is on top; a screen opened from it stays usable.
        if (screen.isVisible()) {
            screen.f9697K0 = true;
            activity.onBackPressed();
        } else if (screen.player != null) screen.player.pause();
    }

    @Override
    public CastReceiver.Status castStatus() {
        PlaybackFragment screen = current();
        if (screen == null) return new CastReceiver.Status("STOPPED", 0, 0);
        Player player = screen.player;
        if (!screen.loaded())
            return new CastReceiver.Status(
                    screen.isHidden() ? "PAUSED_PLAYBACK" : "TRANSITIONING",
                    screen.coordinator.f12289d0, 0);
        int state = player.getPlaybackState();
        String name = state == Player.STATE_ENDED ? "STOPPED"
                : !player.getPlayWhenReady() ? "PAUSED_PLAYBACK"
                : state == Player.STATE_READY ? "PLAYING" : "TRANSITIONING";
        long duration = player.getDuration();
        return new CastReceiver.Status(
                name, player.getCurrentPosition(), duration == C.TIME_UNSET ? 0 : duration);
    }
}
