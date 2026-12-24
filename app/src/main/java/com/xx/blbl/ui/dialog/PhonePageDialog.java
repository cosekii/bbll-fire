package com.xx.blbl.ui.dialog;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.WriterException;
import com.xx.blbl.platform.Toasts;
import com.xx.blbl.cast.CastReceiver;
import com.xx.blbl.ui.MainActivity;
import com.xx.blbl.ui.auth.QrLoginFragment;

/** Shows where a phone on the same network can send links and text. */
public final class PhonePageDialog {
    private PhonePageDialog() {}

    public static void show(MainActivity activity) {
        CastReceiver receiver = activity.castReceiver();
        String address = receiver == null ? null : receiver.address();
        if (address == null) {
            Toasts.makeText(activity, "电视没有连上局域网", Toast.LENGTH_SHORT).show();
            return;
        }
        ImageView code = new ImageView(activity);
        try {
            code.setImageBitmap(QrLoginFragment.qrCode(address + "/"));
        } catch (WriterException impossible) {
            throw new IllegalStateException(impossible);
        }
        TextView help = new TextView(activity);
        help.setGravity(Gravity.CENTER);
        help.setTextSize(18);
        help.setText("手机连同一个 Wi-Fi 扫码，手机就是遥控器：投视频、排队、换画质、打字搜索\n" + address);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(40, 40, 40, 20);
        int size = activity.getResources().getDisplayMetrics().heightPixels / 2;
        panel.addView(code, new LinearLayout.LayoutParams(size, size));
        panel.addView(help);
        new AlertDialog.Builder(activity)
                .setTitle("手机投放与输入")
                .setView(panel)
                .setPositiveButton("知道了", null)
                .show();
    }
}
