package com.xx.blbl.ui.settings;

import com.xx.blbl.R;
import com.xx.blbl.platform.PublicHttp;

import org.json.JSONObject;

/** Compares this build with the latest GitHub release. It downloads nothing. */
final class UpdateCheck {
    private static final String PAGE = "github.com/cosekii/bbll-fire/releases";

    private UpdateCheck() {}

    static void run(SettingsFragment page) {
        android.view.View view = page.requireView();
        android.widget.Toast.makeText(
                view.getContext(), "正在检查新版本", android.widget.Toast.LENGTH_SHORT).show();
        String current = SettingsSnapshot.version();
        new Thread(() -> {
            String result;
            try {
                String latest = new JSONObject(PublicHttp.get(
                        "https://api.github.com/repos/cosekii/bbll-fire/releases/latest"))
                        .getString("tag_name");
                result = newer(latest, current)
                        ? "有新版本 " + latest.replace("v", "") + "，下载地址：\n" + PAGE
                        : "已是最新版本";
            } catch (Exception error) {
                result = "没有连上 GitHub，请到这里查看新版本：\n" + PAGE;
            }
            String message = "当前版本：" + current + "\n" + result;
            view.post(() -> {
                if (page.isResumed())
                    new TvSettingsDialog.Builder(page.requireContext())
                            .setTitle(R.string.check_version)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
            });
        }, "update-check").start();
    }

    /** "v0.3.10" is newer than "0.3.9 (12)". */
    static boolean newer(String tag, String current) {
        String[] theirs = tag.replaceFirst("^v", "").split("\\.");
        String[] ours = current.split(" ")[0].split("\\.");
        for (int i = 0; i < Math.max(theirs.length, ours.length); i++) {
            int a = i < theirs.length ? Integer.parseInt(theirs[i]) : 0;
            int b = i < ours.length ? Integer.parseInt(ours[i]) : 0;
            if (a != b) return a > b;
        }
        return false;
    }
}
