package com.xx.blbl.platform;

import android.content.Context;
import android.content.SharedPreferences;
import com.xx.blbl.AppController;
import com.xx.blbl.model.user.OwnerModel;
import com.xx.blbl.model.video.VideoModel;
import com.xx.blbl.model.video.VideoStatModel;
import org.json.JSONObject;

/** A single resumable item per account; independent of network history availability. */
public final class ContinueWatching {
    /** A shorter look is not worth resuming. */
    private static final long MIN_PROGRESS_MS = 30_000;

    private ContinueWatching() {}
    private static SharedPreferences prefs() {
        return AppController.instance().getSharedPreferences("continue_watching", Context.MODE_PRIVATE);
    }
    private static String key() { return "video_" + AppController.state().userId; }
    private static boolean valid(VideoModel video) {
        return video != null && video.getAid() > 0 && video.getCid() > 0
                && (video.getBvid().matches("BV[0-9A-Za-z]{10}")
                    || (video.getSid() > 0 && video.getEpid() > 0));
    }
    public static void save(VideoModel video, long positionMs, long durationMs) {
        if (!valid(video) || positionMs < MIN_PROGRESS_MS) return;
        if (durationMs > 0 && positionMs >= durationMs - 5000) {
            VideoModel previous = load();
            if (previous != null && previous.getAid() == video.getAid()
                    && previous.getCid() == video.getCid()) prefs().edit().remove(key()).apply();
            return;
        }
        String value = encode(video, positionMs);
        if (value != null) prefs().edit().putString(key(), value).apply();
    }
    /** Only what it takes to play it again: a whole series would not fit into a saved state. */
    public static String encode(VideoModel video, long positionMs) {
        if (!valid(video)) return null;
        try {
            JSONObject value = new JSONObject();
            value.put("aid", video.getAid()).put("cid", video.getCid())
                    .put("sid", video.getSid()).put("epid", video.getEpid())
                    .put("bvid", video.getBvid()).put("title", video.getTitle())
                    .put("pic", video.getPic()).put("duration", video.getDuration())
                    .put("progress", positionMs)
                    .put("pubdate", video.getPubdate() != 0 ? video.getPubdate() : video.getPub_time());
            if (video.getOwner() != null)
                value.put("mid", video.getOwner().getMid()).put("owner", video.getOwner().getName())
                        .put("face", video.getOwner().getFace());
            if (video.getStat() != null) value.put("views", video.getStat().getView());
            return value.toString();
        } catch (Exception ignored) { return null; /* Playback must remain independent of local history. */ }
    }
    public static VideoModel load() {
        VideoModel video = decode(prefs().getString(key(), ""));
        return video != null && video.getProgress() >= MIN_PROGRESS_MS ? video : null;
    }
    public static VideoModel decode(String saved) {
        if (saved == null) return null;
        try {
            JSONObject value = new JSONObject(saved);
            VideoModel video = new VideoModel();
            video.setAid(value.getLong("aid")); video.setCid(value.getLong("cid"));
            video.setSid(value.optLong("sid")); video.setEpid(value.optLong("epid"));
            video.setBvid(value.getString("bvid")); video.setTitle(value.getString("title"));
            video.setPic(value.optString("pic")); video.setDuration(value.optLong("duration"));
            video.setProgress(value.getLong("progress")); video.setPubdate(value.optLong("pubdate"));
            if (!value.optString("mid").isEmpty()) {
                OwnerModel owner = new OwnerModel();
                owner.setMid(value.getString("mid")); owner.setName(value.optString("owner"));
                owner.setFace(value.optString("face"));
                video.setOwner(owner);
            }
            if (value.optLong("views") > 0) {
                VideoStatModel stat = new VideoStatModel();
                stat.setView(value.getLong("views")); video.setStat(stat);
            }
            return valid(video) ? video : null;
        } catch (Exception ignored) { return null; }
    }
}
