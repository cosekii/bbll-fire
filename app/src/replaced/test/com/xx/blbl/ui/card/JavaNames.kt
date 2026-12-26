@file:Suppress("ktlint:standard:function-naming")

package com.xx.blbl.ui.card

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.adapter.RelatedVideosAdapter

/* See the file of the same name in com.xx.blbl.playback. */

internal abstract class Card<T>(parent: ViewGroup, layout: Int) :
    RecyclerView.ViewHolder(UiSupport.inflate(parent, "parent", layout, parent, false)) {
    abstract fun bind(item: T)
}

internal fun VideosAdapter() = RelatedVideosAdapter()
