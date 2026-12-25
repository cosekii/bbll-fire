package com.xx.blbl.platform;

/** Durations and dates on the cards, including the ones the search leaves out. */
public final class DurationTest {
    public static void main(String[] args) {
        String[][] cases = {{"3:8", "03:08"}, {"355:26", "05:55:26"}, {"1:2:3", "01:02:03"},
                {"", ""}, {null, null}, {"直播", "直播"}};
        for (String[] pair : cases) {
            String shown = DisplayFormat.duration(pair[0]);
            if (!java.util.Objects.equals(shown, pair[1])) throw new AssertionError(shown);
        }
        if (!DisplayFormat.byline("UP", 0).equals("UP")) throw new AssertionError("1970 shown");
        if (!DisplayFormat.byline("UP", 1).startsWith("UP · 19")) throw new AssertionError("no date");
        System.out.println("DurationTest ok");
    }
}
