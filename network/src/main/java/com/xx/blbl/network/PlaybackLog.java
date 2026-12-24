package com.xx.blbl.network;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

import java.util.ArrayList;
import java.util.List;

/** Playback diagnostics. Prints cookie names and selected query fields, never credential values. */
public final class PlaybackLog {
    private static final String[] API_FIELDS = {
        "avid", "bvid", "cid", "ep_id", "qn", "quality", "fnval", "fourk", "platform"
    };

    private PlaybackLog() {}

    static void api(Request request, Response response) {
        HttpUrl url = request.url();
        if (!url.encodedPath().toLowerCase(java.util.Locale.ROOT).endsWith("/playurl")) return;
        StringBuilder fields = new StringBuilder();
        for (String name : API_FIELDS) {
            String value = url.queryParameter(name);
            if (value != null) fields.append(name).append('=').append(value).append(' ');
        }
        print("api " + url.encodedPath() + " http=" + response.code() + " " + fields
                + "referer=" + request.header("Referer")
                + " cookies=" + cookieNames(request.header("Cookie"))
                + " ua=" + request.header("User-Agent"));
    }

    static List<String> cookieNames(String header) {
        List<String> names = new ArrayList<>();
        if (header == null) return names;
        for (String pair : header.split(";")) names.add(pair.split("=", 2)[0].trim());
        return names;
    }

    /** The network module has no Android dependency; Android routes System.out to logcat. */
    public static void print(String message) {
        System.out.println("BBLLDiag " + message);
    }
}
