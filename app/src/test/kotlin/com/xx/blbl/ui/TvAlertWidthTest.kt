package com.xx.blbl.ui

import android.view.View
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** TvAlert on a 4K screen where attachBaseContext overrode density without screenWidthDp. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TvAlertWidthTest : ScreenTest() {
    @Test
    fun panelAndButtonsStayInside4kScreenWidth() {
        val cfg = activity.resources.configuration
        cfg.screenWidthDp = 2560
        cfg.screenHeightDp = 1440
        val dm = activity.resources.displayMetrics
        dm.widthPixels = 3840
        dm.heightPixels = 2160
        dm.density = 4f
        dm.densityDpi = 640

        val d = AlertDialog.Builder(activity)
            .setTitle("热门替身视频_2")
            .setItems(arrayOf("稍后观看", "不再推荐")) { _, _ -> }
            .setNegativeButton("取消", null)
            .setPositiveButton("确认", null)
            .show()
        idle(100)
        val decor = checkNotNull(d.window).decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(3840, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(2160, View.MeasureSpec.AT_MOST)
        )
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        assertTrue(
            "panel width ${decor.measuredWidth} exceeds 3840 screen",
            decor.measuredWidth <= 3840
        )
        for (id in listOf(android.R.id.button2, android.R.id.button1)) {
            val b = decor.findViewById<Button>(id)
            val loc = IntArray(2)
            b.getLocationInWindow(loc)
            assertTrue("button $id off screen: x=${loc[0]} w=${b.width}", loc[0] >= 0)
            assertTrue(
                "button $id past panel: ${loc[0] + b.width} > ${decor.measuredWidth}",
                loc[0] + b.width <= decor.measuredWidth
            )
        }
        d.dismiss()
    }
}
