package com.xx.blbl.platform;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Recovered application count, publication-time and duration formatting. */
public final class DisplayFormat {
    private DisplayFormat() {}

    private static final ThreadLocal<DecimalFormat> COUNTS = new ThreadLocal<DecimalFormat>() {
        @Override protected DecimalFormat initialValue() {
            DecimalFormat format = new DecimalFormat("0.#");
            format.setRoundingMode(RoundingMode.FLOOR);
            return format;
        }
    };
    private static final ThreadLocal<Locale> COUNT_LOCALE = new ThreadLocal<>();

    public static String f(long count) {
        if (count < 0) return String.format("%d", count);
        Locale locale = Locale.getDefault();
        if (!locale.equals(COUNT_LOCALE.get())) {
            COUNTS.remove();
            COUNT_LOCALE.set(locale);
        }
        DecimalFormat format = COUNTS.get();
        if (count > 100000000L) return format.format(count / 1.0e8) + "亿";
        if (count > 10000L) return format.format(count / 10000.0) + "万";
        return format.format(count);
    }

    public static String g(long seconds) {
        return relative(seconds, System.currentTimeMillis());
    }

    /** "name · 3天前"; paid courses in the search results have no publication time. */
    public static String byline(String name, long seconds) {
        return seconds <= 0 ? name : name + " · " + g(seconds);
    }

    public static String relative(long seconds, long nowMillis) {
        long elapsed = (nowMillis - seconds * 1000L) / 1000L;
        long days = elapsed / 86400L,
                hours = elapsed % 86400L / 3600L,
                minutes = elapsed % 3600L / 60L;
        if (days >= 1) {
            if (days <= 3) return days + "天前";
            Date published = new Date(seconds * 1000L);
            Date now = new Date(nowMillis);
            String pattern = published.getYear() == now.getYear() ? "MM-dd" : "yyyy-MM-dd";
            return new SimpleDateFormat(pattern, Locale.CHINA).format(published);
        }
        if (hours >= 1) return hours + "小时前";
        return minutes >= 1 ? minutes + "分钟前" : "刚刚";
    }

    /** "昨天 18:09": counted in calendar days, not in blocks of 24 hours. */
    public static String watchedAt(long seconds, long nowMillis) {
        Date watched = new Date(seconds * 1000L);
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(nowMillis);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        int year = day.get(Calendar.YEAR);
        for (String name : new String[] {"今天", "昨天", "前天"}) {
            if (watched.getTime() >= day.getTimeInMillis())
                return name + new SimpleDateFormat(" HH:mm", Locale.CHINA).format(watched);
            day.add(Calendar.DAY_OF_MONTH, -1);
        }
        day.setTime(watched);
        String pattern = day.get(Calendar.YEAR) == year ? "MM-dd HH:mm" : "yyyy-MM-dd";
        return new SimpleDateFormat(pattern, Locale.CHINA).format(watched);
    }

    /** Search sends "3:8" and "355:26"; other pages show 03:08 and 05:55:26. */
    public static String duration(String clock) {
        if (clock == null || !clock.matches("\\d{1,6}(:\\d{1,2}){1,2}")) return clock;
        long seconds = 0;
        for (String part : clock.split(":")) seconds = seconds * 60 + Long.parseLong(part);
        return h(seconds);
    }

    public static String h(long seconds) {
        if (seconds <= 0) return "00:00";
        long hours = seconds / 3600L, minutes = seconds % 3600L / 60L, remainder = seconds % 60L;
        String suffix =
                (minutes < 10 ? "0" : "") + minutes + ":" + (remainder < 10 ? "0" : "") + remainder;
        return hours == 0 ? suffix : (hours < 10 ? "0" : "") + hours + ":" + suffix;
    }
}
