package com.xx.blbl.ui.playback;

public final class StallWatchTest {
    private static void check(boolean expected, boolean actual, String what) {
        if (expected != actual) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        StallWatch watch = new StallWatch();
        for (int i = 0; i < 20; i++) check(false, watch.stuck(0), "too early at " + i);
        check(true, watch.stuck(0), "10 s without moving");
        check(false, watch.stuck(500), "moved again");
        for (int i = 1; i < 100; i++) check(false, watch.stuck(500 + i * 500L), "normal play");
        for (int i = 0; i < 15; i++) watch.stuck(9);
        watch.reset();
        for (int i = 0; i < 20; i++) check(false, watch.stuck(9), "counts from zero after reset");
    }
}
