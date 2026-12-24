package com.xx.blbl.cast;

import android.util.Base64;

import com.xx.blbl.model.video.VideoModel;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** What the Bilibili phone app asks a TV to play: ids, not a stream address. */
public final class CastRequest {
    private static final String MARKER = "_nva_ext_=";
    private static final int MAX_JSON = 256 * 1024;

    public final long aid, cid, episode, season, room, startMs;
    public final String bvid;
    public String title;
    /** Zero-based part of a multi-part video. */
    public final int part;
    /** The link names no time, so the account's last position counts; anyPart: nor a part. */
    public boolean resume, anyPart;

    private CastRequest(JSONObject json, String title) {
        aid = json.optLong("aid");
        cid = json.optLong("cid");
        // Anyone on the LAN can send this, and a malformed number crashes the id conversion.
        String id = json.optString("bvid");
        bvid = BVID.matcher(id).matches() ? "BV" + id.substring(2) : "";
        episode = first(json, "eid", "ep_id", "epId");
        season = first(json, "sid", "season_id", "seasonId");
        room = first(json, "roomId", "room_id");
        long start = first(json, "startPos", "progress");
        // Phones send seconds or milliseconds; no video is ten days long.
        startMs = start > 864_000 ? start : start * 1000;
        part = Math.max(0, json.optInt("page") - 1);
        this.title = title.isEmpty() ? json.optString("title") : title;
    }

    private static long first(JSONObject json, String... names) {
        for (String name : names) if (json.optLong(name) > 0) return json.optLong(name);
        return 0;
    }

    /**
     * Reads the encrypted extension: base64url, AES-CBC, raw deflate, JSON. Returns null when the
     * text holds none. The JSON can carry the phone's own login, so never log it.
     */
    public static CastRequest parse(String text, String title) {
        int at = text.indexOf(MARKER);
        String payload = at < 0 ? text : text.substring(at + MARKER.length());
        int end = payload.indexOf('&');
        if (end >= 0) payload = payload.substring(0, end);
        payload = payload.trim().replace("%3D", "=").replace("%3d", "=");
        if (payload.isEmpty()) return null;
        try {
            byte[] key = "1pzhA828t4i.6Oq@".getBytes("UTF-8");
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(
                    Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(key));
            byte[] packed =
                    cipher.doFinal(
                            Base64.decode(
                                    payload.replace('+', '-').replace('/', '_'),
                                    Base64.URL_SAFE));
            CastRequest request =
                    new CastRequest(new JSONObject(new String(inflate(packed), "UTF-8")), title);
            return request.playable() ? request : null;
        } catch (Exception notAnExtension) {
            return null;
        }
    }

    private static final Pattern URLS =
            Pattern.compile("(?:https?://)?(?:[\\w-]+\\.)*(?:bilibili\\.com|b23\\.tv)/[^\\s\"'<>]+");
    private static final Pattern BVID = Pattern.compile("(?i:bv)(1[0-9A-Za-z]{9})(?![0-9A-Za-z])");
    private static final Pattern AID = Pattern.compile("(?<![0-9A-Za-z])(?i:av)(\\d{2,})");
    private static final Pattern EPISODE = Pattern.compile("/ep(\\d+)");
    private static final Pattern SEASON = Pattern.compile("/ss(\\d+)");
    private static final Pattern ROOM =
            Pattern.compile("live\\.bilibili\\.com/(?:h5/|blanc/)?(\\d+)");
    private static final Pattern PART = Pattern.compile("[?&]p=(\\d{1,5})");
    private static final Pattern TIME = Pattern.compile("[?&]t=(\\d{1,6})");

    /**
     * Finds the video in shared text: a page address, a b23.tv short link or a bare BV/av number.
     * Short links need the network. Returns null when there is no video.
     */
    public static CastRequest fromShare(String text) {
        // A title may look like a video number ("AV1 ..."), so addresses come first.
        for (Matcher links = URLS.matcher(text); links.find(); ) {
            String link = links.group();
            for (int hop = 0; link != null && hop < 5; hop++) {
                CastRequest request = fromLink(link);
                if (request != null) return request;
                link = redirect(link);
            }
        }
        return fromLink(text);
    }

    private static CastRequest fromLink(String link) {
        try {
            JSONObject json = new JSONObject();
            Object[][] ids = {
                {"bvid", BVID}, {"aid", AID}, {"ep_id", EPISODE}, {"season_id", SEASON},
                {"roomId", ROOM}, {"page", PART}, {"startPos", TIME}
            };
            for (Object[] id : ids) {
                Matcher found = ((Pattern) id[1]).matcher(link);
                if (found.find())
                    json.put((String) id[0], (id[1] == BVID ? "BV" : "") + found.group(1));
            }
            CastRequest request = new CastRequest(json, "");
            request.resume = !json.has("startPos");
            request.anyPart = request.resume && !json.has("page");
            return request.playable() ? request : null;
        } catch (org.json.JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Next address of a short link, only ever asking Bilibili's own hosts. */
    private static String redirect(String link) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL("https://" + link.replaceFirst("^https?://", ""));
            if (!url.getHost().matches("(?:.+\\.)?(?:b23\\.tv|bilibili\\.com)")) return null;
            connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0");
            String next = connection.getHeaderField("Location");
            return next == null ? null : new URL(url, next).toString();
        } catch (java.io.IOException unreachable) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static byte[] inflate(byte[] packed) throws Exception {
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = inflater.inflate(buffer)) > 0; ) {
                out.write(buffer, 0, count);
                if (out.size() > MAX_JSON) throw new IllegalArgumentException("too large");
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }

    private boolean playable() {
        return aid > 0 || !bvid.isEmpty() || episode > 0 || season > 0 || room > 0;
    }

    public VideoModel toVideo() {
        VideoModel video = new VideoModel();
        video.setTitle(title);
        if (room > 0) {
            video.setAid(room);
            video.setRedirect_url("https://live.bilibili.com/" + room);
            return video;
        }
        video.setAid(aid);
        video.setBvid(bvid);
        video.setCid(cid);
        video.setEpid(episode);
        video.setSid(season);
        return video;
    }

    @Override
    public String toString() {
        return "aid=" + aid + " bvid=" + bvid + " cid=" + cid + " ep=" + episode + " season="
                + season + " room=" + room + " part=" + part + " start=" + startMs + "ms";
    }
}
