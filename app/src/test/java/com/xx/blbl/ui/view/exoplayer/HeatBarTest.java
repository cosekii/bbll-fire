package com.xx.blbl.ui.view.exoplayer;

import java.util.Arrays;

/** The curve peaks where the comments are, and too few comments draw nothing. */
public final class HeatBarTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        check(Arrays.equals(new float[] {1.5f, 20f}, HeatBarView.times(
                "<i><d p=\"1.5,1,25\">a</d><d p=\"20,1,25\">b</d></i>")));
        float[] seconds = new float[60];
        Arrays.fill(seconds, 50.5f);
        float[] levels = HeatBarView.levels(seconds, 100_000);
        check(levels[50] == 1 && levels[10] == 0);
        check(HeatBarView.levels(new float[3], 100_000) == null);
        System.out.println("HeatBarTest ok");
    }
}
