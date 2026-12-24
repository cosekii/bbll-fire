package com.xx.blbl.playback;

import com.kuaishou.akdanmaku.data.DanmakuItemData;

import java.util.ArrayList;
import java.util.List;

/** Repeats merge within five seconds, and a second never holds more than fifteen lines. */
public final class DanmakuThinTest {
    private static DanmakuItemData line(long at, String text) {
        return new DanmakuItemData(at, at, text, 1, 25, 0xffffff, 0, 1, 0, null, 0);
    }

    private static void check(boolean ok, Object actual) {
        if (!ok) throw new AssertionError(actual);
    }

    public static void main(String[] args) {
        List<DanmakuItemData> in = new ArrayList<>();
        in.add(line(5_999, "b"));
        in.add(line(1_000, "b"));
        in.add(line(6_000, "b"));
        List<DanmakuItemData> out = DanmakuBridge.thin(in);
        check(out.size() == 2 && out.get(0).getContent().equals("b ×2")
                && out.get(1).getContent().equals("b"), out);
        in.clear();
        for (int i = 0; i < 40; i++) in.add(line(2_000 + i, "line " + i));
        in.add(line(3_000, "next"));
        out = DanmakuBridge.thin(in);
        check(out.size() == 16 && out.get(15).getContent().equals("next"), out);
        check(DanmakuBridge.thin(new ArrayList<>()).isEmpty(), "empty");
        System.out.println("DanmakuThinTest ok");
    }
}
