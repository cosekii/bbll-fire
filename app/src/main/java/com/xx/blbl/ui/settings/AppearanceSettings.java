package com.xx.blbl.ui.settings;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;

import com.xx.blbl.R;
import com.xx.blbl.model.SettingModel;
import com.xx.blbl.platform.Look;

import java.util.ArrayList;
import java.util.List;

/** The 外观 page. Row 0 is the theme that the 通用 page also offers, the others belong to Look. */
final class AppearanceSettings {
    static final int CATEGORY = 5;
    private static final String REOPEN = "appearance";
    private static final String[] TITLES = {
        "界面风格", "背景通透度", "文字粗细", "选中效果", "强调色", "封面圆角", "减少动画"
    };
    private static final String[] KEYS = {
        "theme", Look.BACKGROUND, Look.FONT, Look.FOCUS, Look.ACCENT, Look.RADIUS, Look.REDUCE_MOTION
    };
    /** The position is the stored value. */
    private static final String[][] OPTIONS = {
        null,
        {"标准", "高", "低", "关闭"},
        {"中等", "系统默认"},
        {"放大和阴影", "仅放大", "描边"},
        {"白色", "粉色", "蓝色", "紫色"},
        {"标准", "小", "大"},
        {"关", "开"}
    };

    private AppearanceSettings() {}

    private static String[] options(SettingsFragment page, int row) {
        return row == 0 ? page.getResources().getStringArray(R.array.themes) : OPTIONS[row];
    }

    static List<Object> rows(SettingsFragment page) {
        SharedPreferences prefs = Look.prefs(page.requireContext());
        List<Object> rows = new ArrayList<>();
        for (int row = 0; row < KEYS.length; row++) {
            String[] options = options(page, row);
            int value = prefs.getInt(KEYS[row], row == 0 ? 1 : 0);
            rows.add(new SettingModel(
                    TITLES[row], options[Math.max(0, Math.min(value, options.length - 1))]));
        }
        return rows;
    }

    static void click(SettingsFragment page, View view, int row) {
        String[] options = options(page, row);
        new TvSettingsDialog.Builder(view.getContext(), view)
                .setTitle(row == 1 ? "背景通透度（背景取自选中视频的封面）" : TITLES[row])
                .setItems(
                        options,
                        row == 0
                                ? new PreferenceChoiceHandler(page, options, 3)
                                : (dialog, choice) -> save(page, row, choice))
                .show();
    }

    private static void save(SettingsFragment page, int row, int choice) {
        SharedPreferences prefs = Look.prefs(page.requireContext());
        if (prefs.getInt(KEYS[row], 0) == choice) return;
        prefs.edit().putInt(KEYS[row], choice).apply();
        Bundle arguments = new Bundle();
        arguments.putInt(REOPEN, row);
        page.setArguments(arguments);
        // Every view has read its font, colours and corners already.
        page.requireActivity().recreate();
    }

    /** The row whose change recreated the screen, or -1. */
    static int changedRow(SettingsFragment page) {
        Bundle arguments = page.getArguments();
        int row = arguments == null ? -1 : arguments.getInt(REOPEN, -1);
        if (arguments != null) arguments.remove(REOPEN);
        return row;
    }
}
