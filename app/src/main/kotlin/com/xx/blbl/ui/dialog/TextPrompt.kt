package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.platform.FieldFocus
import com.xx.blbl.platform.Look
import java.lang.ref.WeakReference

private var latest = WeakReference<EditText>(null)

/** The field of the open prompt. A dialog has the focus of its own window, not the activity's. */
internal val promptField get() = latest.get()?.takeIf { it.isAttachedToWindow }

/** Asks for one line of text that starts as [text]. [other] is one more button. */
fun Context.askForText(
    title: String,
    text: String,
    other: Pair<String, (String) -> Unit>? = null,
    done: (String) -> Unit
): AlertDialog {
    val field = EditText(this)
    latest = WeakReference(field)
    field.hint = "扫过码的手机也能在这里打字"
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
        .setNeutralButton(other?.first) { _, _ ->
            other?.second?.invoke(field.text.toString().trim())
        }
        .show()
    field.setOnEditorActionListener { _, action, _ ->
        // An enter key without an action opens the keyboard.
        (action == EditorInfo.IME_ACTION_DONE).also {
            if (it) prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }
    }
    return prompt
}
