package com.xx.blbl.ui.dialog;

import com.xx.blbl.platform.Look;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import com.google.zxing.WriterException;
import com.xx.blbl.R;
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
            code.setBackgroundResource(R.drawable.cover_shape);
            code.setClipToOutline(true);
            code.setImageBitmap(QrLoginFragment.qrCode(address + "/"));
        } catch (WriterException impossible) {
            throw new IllegalStateException(impossible);
        }
        TextView help = new TextView(activity);
        help.setGravity(Gravity.CENTER);
        help.setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(26));
        help.setTextColor(0xFFD1D1D6);
        help.setLineSpacing(Look.px(8), 1);
        help.setPadding(0, Look.px(28), 0, 0);
        help.setText("手机连同一个 Wi-Fi，扫码后可以打字搜索、投视频、换画质\n" + address);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(Look.px(40), Look.px(32), Look.px(40), Look.px(8));
        int size = activity.getResources().getDisplayMetrics().heightPixels * 2 / 5;
        panel.addView(code, new LinearLayout.LayoutParams(size, size));
        panel.addView(help);
        new AlertDialog.Builder(activity)
                .setTitle("手机投放与输入")
                .setView(panel)
                .setPositiveButton("知道了", null)
                .show();
    }
}
