package com.xx.blbl.platform;

import java.util.GregorianCalendar;

public final class WatchedAtTest {
    private static long at(int year, int month, int day, int hour, int minute) {
        return new GregorianCalendar(year, month - 1, day, hour, minute).getTimeInMillis();
    }

    private static void check(long watched, String expected) {
        String shown = DisplayFormat.watchedAt(watched / 1000, at(2026, 1, 2, 5, 17));
        if (!shown.equals(expected)) throw new AssertionError(shown + " != " + expected);
    }

    public static void main(String[] args) {
        check(at(2026, 1, 2, 0, 0), "今天 00:00");
        check(at(2026, 1, 1, 18, 9), "昨天 18:09");
        check(at(2025, 12, 31, 23, 59), "前天 23:59");
        check(at(2025, 12, 30, 23, 59), "2025-12-30");
        String shown = DisplayFormat.watchedAt(at(2026, 3, 1, 8, 5) / 1000, at(2026, 6, 1, 5, 0));
        if (!shown.equals("03-01 08:05")) throw new AssertionError(shown);
    }
}
