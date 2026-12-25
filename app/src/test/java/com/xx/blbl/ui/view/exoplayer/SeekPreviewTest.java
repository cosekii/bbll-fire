package com.xx.blbl.ui.view.exoplayer;

public final class SeekPreviewTest {
    private static void check(int expected, int[] starts, long seconds) {
        int actual = SeekPreviewView.frame(starts, seconds);
        if (actual != expected)
            throw new AssertionError(seconds + " s: expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) {
        int[] starts = {0, 0, 5, 11, 20};
        check(0, starts, -3);
        check(0, starts, 0);
        check(0, starts, 4);
        check(1, starts, 5);
        check(1, starts, 10);
        check(2, starts, 11);
        check(3, starts, 9999);
        if (SeekPreviewView.frame(new int[0], 5) >= 0
                || SeekPreviewView.frame(new int[] {0}, 5) >= 0)
            throw new AssertionError("a table without pictures gave one");
    }
}
