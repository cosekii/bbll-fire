package com.xx.blbl.ui.dialog

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.model.user.OwnerModel

/** Asks which of the people who made a video to [open]. */
fun Context.ownerChoice(staff: List<OwnerModel>, open: (OwnerModel) -> Unit): AlertDialog =
    AlertDialog.Builder(this)
        .setTitle(R.string.up_info)
        .setItems(staff.map { "${it.title}：${it.name}" }.toTypedArray()) { _, index ->
            open(staff[index])
        }
        .create()
