package com.xx.blbl.model;

import com.google.gson.Gson;
import com.xx.blbl.model.live.LiveRoomItem;

/** A room without a cover shows a picture of its stream. */
public final class LiveRoomCoverTest {
    private static void check(String json, String cover) {
        String actual = new Gson().fromJson(json, LiveRoomItem.class).getCover();
        if (!cover.equals(actual)) throw new AssertionError(json + " gave " + actual);
    }

    public static void main(String[] args) {
        check("{\"cover\":\"a\",\"keyframe\":\"b\"}", "a");
        check("{\"cover\":\"\",\"keyframe\":\"b\"}", "b");
        check("{\"cover\":null,\"keyframe\":null}", "");
        check("{}", "");
        System.out.println("LiveRoomCoverTest ok");
    }
}
