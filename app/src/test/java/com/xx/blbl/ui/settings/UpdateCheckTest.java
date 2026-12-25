package com.xx.blbl.ui.settings;

public final class UpdateCheckTest {
    private static void check(boolean expected, String tag, String current) {
        if (UpdateCheck.newer(tag, current) != expected)
            throw new AssertionError(tag + " against " + current);
    }

    public static void main(String[] args) {
        check(true, "v0.3.10", "0.3.9 (12)");
        check(false, "v0.3.4", "0.3.4 (7)");
        check(false, "v0.3.4", "0.3.5 (8)");
        check(true, "v0.4", "0.3.9 (12)");
        check(true, "v1.0.0", "0.9.9 (30)");
        check(false, "v0.4", "0.4.0 (13)");
    }
}
