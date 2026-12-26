package com.xx.blbl.ui.dialog

import android.annotation.SuppressLint
import android.content.Context
import android.view.Window
import androidx.appcompat.app.AppCompatDialog
import com.xx.blbl.R
import com.xx.blbl.platform.Look

/** A dialog in the look of the app. */
abstract class PanelDialog(context: Context, layout: Int) :
    AppCompatDialog(context, R.style.DialogTheme) {
    init {
        Look.apply(getContext())
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        // Without a parent the panel is as large as its content.
        @SuppressLint("InflateParams")
        val panel = layoutInflater.inflate(layout, null)
        setContentView(panel)
        setCanceledOnTouchOutside(true)
    }

    protected fun <V : android.view.View> part(id: Int): V = checkNotNull(findViewById(id))
}
