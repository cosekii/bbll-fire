package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.platform.FieldFocus
import com.xx.blbl.platform.Look

/** Asks for one line of text that starts as [text]. */
fun Context.askForText(title: String, text: String, done: (String) -> Unit) {
    val field = EditText(this)
    field.setSingleLine()
    field.imeOptions = EditorInfo.IME_ACTION_DONE
    FieldFocus.letLeave(field, null)
    field.setText(text)
    val inset = FrameLayout(this)
    inset.setPadding(Look.px(40), Look.px(16), Look.px(40), 0)
    inset.addView(field)
    val prompt = AlertDialog.Builder(this)
        .setTitle(title)
        .setView(inset)
        .setNegativeButton("取消", null)
        .setPositiveButton("确定") { _, _ -> done(field.text.toString().trim()) }
        .show()
    field.setOnEditorActionListener { _, action, _ ->
        // An enter key without an action opens the keyboard.
        (action == EditorInfo.IME_ACTION_DONE).also {
            if (it) prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }
    }
}
