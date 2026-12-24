package com.xx.blbl.playback;

import com.kuaishou.akdanmaku.data.DanmakuItemData;
import com.xx.blbl.network.DanmakuItem;

import java.util.*;

/** Translate independent network records to the published renderer's public model. */
public final class DanmakuBridge {
    private DanmakuBridge() {}

    public static List<DanmakuItemData> convert(List<DanmakuItem> source) {
        List<DanmakuItemData> result = new ArrayList<>();
        for (DanmakuItem item : source)
            result.add(
                    new DanmakuItemData(
                            item.getId(),
                            item.getPositionMillis(),
                            item.getContent(),
                            item.getMode(),
                            item.getTextSize(),
                            item.getColor(),
                            0,
                            DanmakuItemData.DANMAKU_STYLE_NONE,
                            item.getRank(),
                            null,
                            0));
        return result;
    }

    private static final int REPEAT_MS = 5_000;
    private static final int PER_SECOND = 15;

    /**
     * Shows a line repeated within five seconds once, as "text ×N", and at most fifteen lines a
     * second. A wall of one line at fifty a second took the TV longer than a frame to lay out.
     */
    public static List<DanmakuItemData> thin(List<DanmakuItemData> source) {
        List<DanmakuItemData> sorted = new ArrayList<>(source);
        Collections.sort(sorted, (a, b) -> Long.compare(a.getPosition(), b.getPosition()));
        List<DanmakuItemData> kept = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        Map<String, Integer> latest = new HashMap<>();
        long second = -1;
        int shown = 0;
        for (DanmakuItemData item : sorted) {
            Integer first = latest.get(item.getContent());
            if (first != null
                    && item.getPosition() - kept.get(first).getPosition() < REPEAT_MS) {
                counts.set(first, counts.get(first) + 1);
                continue;
            }
            if (item.getPosition() / 1000 != second) {
                second = item.getPosition() / 1000;
                shown = 0;
            }
            if (++shown > PER_SECOND) continue;
            latest.put(item.getContent(), kept.size());
            kept.add(item);
            counts.add(1);
        }
        for (int i = 0; i < kept.size(); i++) {
            if (counts.get(i) == 1) continue;
            DanmakuItemData item = kept.get(i);
            kept.set(i, new DanmakuItemData(item.getDanmakuId(), item.getPosition(),
                    item.getContent() + " ×" + counts.get(i), item.getMode(), item.getTextSize(),
                    item.getTextColor(), item.getScore(), item.getDanmakuStyle(), item.getRank(),
                    item.getUserId(), item.getMergedType()));
        }
        return kept;
    }
}
