package com.xx.blbl.platform;

import android.content.Context;
import android.content.SharedPreferences;

import com.xx.blbl.R;

/** Appearance choices, all from 外观设置. Applied over whichever theme is active. */
public final class Look {
    public static final String BACKGROUND = "look_background", FONT = "look_font",
            FOCUS = "look_focus", ACCENT = "look_accent", RADIUS = "look_radius",
            REDUCE_MOTION = "look_reduce_motion";
    public static final int SHADOW = 0, OUTLINE = 2, NO_ARTWORK = 3;

    private static final int[] ACCENTS = {
        0, R.style.LookAccentPink, R.style.LookAccentBlue, R.style.LookAccentPurple
    };
    private static final int[] RADII = {18, 8, 30};

    /** Set by {@link #apply}; read by every cover on screen. */
    public static int background, focus, radius = RADII[0];
    public static boolean reduceMotion;

    private static float scale = 1;

    private Look() {}

    /** A length of the 1920-wide design on this screen, by the same table as the px dimens. */
    public static int px(int length) {
        return Math.round(length * scale);
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("BLBL", 0);
    }

    /** A dialog has its own theme, so it needs this call as well as the activity. */
    public static void apply(Context context) {
        SharedPreferences prefs = prefs(context);
        // Sticks with 1 GB start without the blurred background; 外观设置 can turn it on.
        if (!prefs.contains(BACKGROUND) && memory(context) < 1300L << 20)
            prefs.edit().putInt(BACKGROUND, NO_ARTWORK).apply();
        background = prefs.getInt(BACKGROUND, 0);
        focus = prefs.getInt(FOCUS, SHADOW);
        scale = context.getResources().getDimension(R.dimen.px1000) / 1000;
        radius = px(RADII[choice(prefs, RADIUS, RADII.length)]);
        reduceMotion = prefs.getInt(REDUCE_MOTION, 0) != 0;
        TvMotion.systemScale = android.provider.Settings.Global.getFloat(
                context.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        int accent = ACCENTS[choice(prefs, ACCENT, ACCENTS.length)];
        if (accent != 0) context.getTheme().applyStyle(accent, true);
        if (prefs.getInt(FONT, 0) != 0) context.getTheme().applyStyle(R.style.LookSystemFont, true);
    }

    private static long memory(Context context) {
        android.app.ActivityManager.MemoryInfo info = new android.app.ActivityManager.MemoryInfo();
        ((android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE))
                .getMemoryInfo(info);
        return info.totalMem;
    }

    private static int choice(SharedPreferences prefs, String key, int count) {
        return Math.max(0, Math.min(prefs.getInt(key, 0), count - 1));
    }
}
