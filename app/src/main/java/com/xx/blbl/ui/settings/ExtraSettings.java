package com.xx.blbl.ui.settings;

import com.xx.blbl.platform.Look;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import androidx.appcompat.app.AlertDialog;

import com.xx.blbl.AppController;
import com.xx.blbl.cast.CastReceiver;
import com.xx.blbl.model.SettingModel;
import com.xx.blbl.ui.dialog.PhonePageDialog;

import java.util.ArrayList;
import java.util.List;

/** Rows after the original ones: casting on the common page, switches on the player page. */
public final class ExtraSettings {
    public static final String CLOCK = "clockWhilePlaying",
            HEAT = "showHeatBar",
            SKIP = "skipOpeningEnding";
    private static final int COMMON = 0, PLAYER = 1, FIRST_COMMON = 7, FIRST_PLAYER = 17;
    private static final String[] PLAYER_KEYS = {CLOCK, HEAT, SKIP};
    private static final String[] PLAYER_TITLES = {"播放时显示时钟", "高能进度条", "番剧自动跳过片头片尾"};

    private ExtraSettings() {}

    private static SharedPreferences preferences() {
        return AppController.instance().getSharedPreferences("BLBL", 0);
    }

    public static boolean enabled(String key) {
        return preferences().getBoolean(key, !key.equals(CLOCK));
    }

    private static String onOff(boolean value) {
        return value ? "开" : "关";
    }

    static void append(SettingsFragment page) {
        List<Object> common = new ArrayList<>(page.f9549R0.subList(0, FIRST_COMMON));
        common.add(new SettingModel("接收手机投屏", onOff(enabled(CastReceiver.ENABLED))));
        common.add(new SettingModel("投屏设备名称", CastReceiver.deviceName(page.requireContext())));
        common.add(new SettingModel("手机投放与输入", "扫码打开"));
        page.f9549R0 = common;
        List<Object> player = new ArrayList<>(page.f9550S0.subList(0, FIRST_PLAYER));
        for (int i = 0; i < PLAYER_KEYS.length; i++)
            player.add(new SettingModel(PLAYER_TITLES[i], onOff(enabled(PLAYER_KEYS[i]))));
        page.f9550S0 = player;
    }

    static void clickCommon(SettingsFragment page, View view, int row) {
        switch (row - FIRST_COMMON) {
            case 0:
                choose(page, view, COMMON, row, "接收手机投屏", CastReceiver.ENABLED);
                break;
            case 1:
                rename(page, row);
                break;
            case 2:
                PhonePageDialog.show(page.hostActivity());
                break;
            default:
                break;
        }
    }

    static void clickPlayer(SettingsFragment page, View view, int row) {
        int index = row - FIRST_PLAYER;
        if (index >= 0 && index < PLAYER_KEYS.length)
            choose(page, view, PLAYER, row, PLAYER_TITLES[index], PLAYER_KEYS[index]);
    }

    private static void choose(
            SettingsFragment page, View view, int list, int row, String title, String key) {
        String[] options = {"开", "关"};
        new TvSettingsDialog.Builder(view.getContext(), view)
                .setTitle(title)
                .setItems(
                        options,
                        (dialog, choice) -> {
                            preferences().edit().putBoolean(key, choice == 0).apply();
                            SettingsFragment.j0(page, list, row, options[choice]);
                            if (key.equals(CastReceiver.ENABLED))
                                page.hostActivity().restartCastReceiver();
                        })
                .show();
    }

    private static void rename(SettingsFragment page, int row) {
        EditText field = new EditText(page.requireContext());
        field.setSingleLine();
        com.xx.blbl.platform.FieldFocus.letLeave(field, null);
        field.setText(CastReceiver.deviceName(page.requireContext()));
        FrameLayout inset = new FrameLayout(page.requireContext());
        inset.setPadding(Look.px(40), Look.px(16), Look.px(40), 0);
        inset.addView(field);
        new AlertDialog.Builder(page.requireContext())
                .setTitle("投屏设备名称（留空恢复默认）")
                .setView(inset)
                .setNegativeButton("取消", null)
                .setPositiveButton(
                        "确定",
                        (dialog, which) -> {
                            preferences()
                                    .edit()
                                    .putString(
                                            CastReceiver.NAME, field.getText().toString().trim())
                                    .apply();
                            SettingsFragment.j0(
                                    page,
                                    COMMON,
                                    row,
                                    CastReceiver.deviceName(page.requireContext()));
                            page.hostActivity().restartCastReceiver();
                        })
                .show();
    }
}
