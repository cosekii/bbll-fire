package com.xx.blbl.playback;

import com.xx.blbl.model.subtitle.SubtitleInfoModel;

import java.util.Arrays;
import java.util.List;

public final class SubtitleChoiceTest {
    public static void main(String[] args) {
        List<SubtitleInfoModel> list = Arrays.asList(row("zh-CN"), row("en-US"));
        check(PlaybackCoordinator.subtitleIndex(list, "en-US", false), 1);
        check(PlaybackCoordinator.subtitleIndex(list, "", true), 2);
        check(PlaybackCoordinator.subtitleIndex(list, null, true), 0);
        check(PlaybackCoordinator.subtitleIndex(list, null, false), 2);
        check(PlaybackCoordinator.subtitleIndex(list, "ja", false), 2);
        System.out.println("ok SubtitleChoiceTest");
    }

    private static SubtitleInfoModel row(String language) {
        SubtitleInfoModel row = new SubtitleInfoModel();
        row.setLan(language);
        return row;
    }

    private static void check(int actual, int expected) {
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
    }
}
