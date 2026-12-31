package com.xx.blbl.ui.dialog

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.ui.playback.SleepTimer

/** Picks when playback stops: never, after 15/30/60/90 minutes, or after this episode. */
internal class SleepTimerDialog(
    context: Context,
    private val sleep: SleepTimer,
    live: Boolean,
    private val onClose: () -> Unit = {}
) : PanelDialog(context, R.layout.dialog_sleep_timer) {
    private var closed = false

    init {
        val box: ViewGroup = part(R.id.sleep_choices)
        for (option in sleep.options(live)) {
            val item = LayoutInflater.from(context)
                .inflate(R.layout.item_sleep_choice, box, false) as TextView
            item.text = sleep.label(option)
            item.setOnClickListener {
                sleep.select(option)
                dismiss()
            }
            box.addView(item)
        }
    }

    override fun onStop() {
        sleep.untrack(this)
        super.onStop()
        if (!closed) {
            closed = true
            onClose()
        }
    }
}
