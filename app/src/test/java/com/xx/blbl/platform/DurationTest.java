package com.xx.blbl.platform;

/** Durations from the search look like the ones on every other page. */
public final class DurationTest {
    public static void main(String[] args) {
        String[][] cases = {{"3:8", "03:08"}, {"355:26", "05:55:26"}, {"1:2:3", "01:02:03"},
                {"", ""}, {null, null}, {"直播", "直播"}};
        for (String[] pair : cases) {
            String shown = DisplayFormat.duration(pair[0]);
            if (!java.util.Objects.equals(shown, pair[1])) throw new AssertionError(shown);
        }
        System.out.println("DurationTest ok");
    }
}
