package com.xx.blbl.ui.card

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.os.Process
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.RecyclerFocus
import java.util.concurrent.Executors

/** Compares lists; tests wait for it. */
internal val cardWorker = Executors.newSingleThreadExecutor { task ->
    val quietly = {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        task.run()
    }
    Thread(quietly, "BBLL-video-cards")
}

/** What a card shows. [key] tells the same video in another answer of the server. */
private class Shown(video: VideoModel, val key: String) {
    val cover = video.shownCover()
    val text = listOf(
        video.title,
        video.bangumi?.long_title,
        video.duration,
        video.pubdate,
        video.owner?.name,
        video.stat?.view,
        video.stat?.danmaku
    )
}

private fun describe(videos: List<VideoModel>): List<Shown> {
    val seen = HashMap<String, Int>()
    return videos.mapIndexed { row, video ->
        val id = when {
            video.epid > 0 -> "ep:${video.epid}"
            !video.bvid.isNullOrEmpty() -> "bv:${video.bvid}"
            video.aid > 0 -> "av:${video.aid}"
            else -> "row:$row"
        }
        val number = seen[id] ?: 0
        seen[id] = number + 1
        Shown(video, "$id#$number")
    }
}

private class Changes(val old: List<Shown>, val new: List<Shown>) : DiffUtil.Callback() {
    override fun getOldListSize() = old.size

    override fun getNewListSize() = new.size

    override fun areItemsTheSame(before: Int, after: Int) = old[before].key == new[after].key

    override fun areContentsTheSame(before: Int, after: Int) =
        sameCover(before, after) && old[before].text == new[after].text

    /** Anything but null keeps the picture. */
    override fun getChangePayload(before: Int, after: Int) = sameCover(before, after).takeIf { it }

    private fun sameCover(before: Int, after: Int) = old[before].cover == new[after].cover
}

/**
 * Videos of which only the changed ones are drawn again. The lists are compared on a thread of
 * their own; the focus and the place in the list stay with their video.
 */
class VideosAdapter :
    CardAdapter<VideoModel>(::VideoCard, ::openVideo),
    View.OnAttachStateChangeListener {
    private val main = Handler(Looper.getMainLooper())
    private var list: RecyclerView? = null
    private val layout get() = list?.layoutManager as? LinearLayoutManager

    private var shown = emptyList<Shown>()

    /** What will show once the comparison is done. */
    private var latest = emptyList<VideoModel>()

    /** Only the newest list may show. */
    @Volatile private var generation = 0

    private var focusedKey: String? = null
    private var focusedPosition = 0

    /** Counted to see whether the user moved on while the list was laid out. */
    private var focusMoves = 0
    private var changing = false

    private var nextToTop = false
    private var toTop = false

    /** The user went up to the tabs, so the list stays at its top. */
    private var atTabs = false

    private val focusListener = ViewTreeObserver.OnGlobalFocusChangeListener { old, new ->
        val list = list ?: return@OnGlobalFocusChangeListener
        val inside = listOfNotNull(old, new)
            .any { it === list || list.findContainingItemView(it) != null }
        if (inside && !changing && !list.isComputingLayout) focusMoves++
    }

    override fun onAttachedToRecyclerView(view: RecyclerView) {
        super.onAttachedToRecyclerView(view)
        list = view
        view.addOnAttachStateChangeListener(this)
        if (view.isAttachedToWindow) onViewAttachedToWindow(view)
    }

    override fun onDetachedFromRecyclerView(view: RecyclerView) {
        cancelPendingUpdates()
        view.removeOnAttachStateChangeListener(this)
        onViewDetachedFromWindow(view)
        super.onDetachedFromRecyclerView(view)
    }

    override fun onViewAttachedToWindow(view: View) =
        view.viewTreeObserver.addOnGlobalFocusChangeListener(focusListener)

    override fun onViewDetachedFromWindow(view: View) =
        view.viewTreeObserver.removeOnGlobalFocusChangeListener(focusListener)

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isNotEmpty() && holder is VideoCard) {
            holder.bindText(items[position] as VideoModel)
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    override fun appendItems(more: List<Any?>) = replaceItems(latest + more)

    override fun replaceItems(data: List<Any?>) {
        val videos = data.filterIsInstance<VideoModel>()
        val next = describe(videos)
        val token = ++generation
        latest = videos
        toTop = toTop || nextToTop
        nextToTop = false
        val changes = Changes(shown, next)
        if (shown.isEmpty()) return show(videos, next, DiffUtil.calculateDiff(changes))
        cardWorker.execute {
            if (token != generation) return@execute
            val result = DiffUtil.calculateDiff(changes)
            main.post { if (token == generation) show(videos, next, result) }
        }
    }

    private fun show(videos: List<VideoModel>, next: List<Shown>, changes: DiffUtil.DiffResult) {
        val hadFocus = list?.hasFocus() == true
        val place = layout?.let { place(it, false) }
        val token = generation
        val moves = focusMoves
        val fromTop = toTop || atTabs
        toTop = false
        changing = true
        items.clear()
        items.addAll(videos)
        shown = next
        changes.dispatchUpdatesTo(this)
        changing = false

        val target = if (fromTop) minOf(0, next.lastIndex) else find(focusedKey, focusedPosition)
        if (target < 0) {
            focusedKey = null
            lastFocusedItem = null
        } else if (hadFocus || focusedKey != null) {
            focusedKey = next[target].key
            focusedPosition = target
        }
        val list = list ?: return
        if (fromTop) {
            layout?.scrollToPositionWithOffset(0, 0)
        } else {
            layout?.let { restoreViewportState(place, it) }
        }
        list.postOnAnimation {
            val untouched = token == generation && moves == focusMoves
            if (untouched && hadFocus && target >= 0 && list.isShown) focus(list, target)
        }
    }

    /** The row of the video, or if it is gone, of the one in its place; -1 in an empty list. */
    private fun find(key: String?, position: Int) = shown.indexOfFirst { it.key == key }
        .takeIf { it >= 0 } ?: minOf(position, shown.lastIndex)

    private fun focus(list: RecyclerView, position: Int) {
        val card = list.findViewHolderForAdapterPosition(position)
        if (card != null) card.itemView.requestFocus() else RecyclerFocus.request(list, position)
    }

    override fun rememberFocusedItem(view: View, position: Int) {
        atTabs = false
        lastFocusedItem = view
        val video = shown.getOrNull(position) ?: return
        focusedKey = video.key
        focusedPosition = position
    }

    override fun restoreFocus() {
        val list = list?.takeIf { it.isShown } ?: return
        val position = focusedKey?.let { find(it, focusedPosition) } ?: return
        if (position >= 0) focus(list, position)
    }

    override fun clearRememberedFocus() {
        super.clearRememberedFocus()
        focusedKey = null
        focusedPosition = 0
        focusMoves++
        atTabs = true
    }

    override fun resetPositionOnNextUpdate() {
        nextToTop = true
    }

    /** Call before clearing [items]. */
    override fun cancelPendingUpdates() {
        generation++
        list = null
        shown = emptyList()
        latest = emptyList()
    }

    override fun captureViewportState(layout: LinearLayoutManager) = place(layout, true)

    private fun place(layout: LinearLayoutManager, ofLastFocus: Boolean): Parcelable? {
        val list = list ?: return null
        val focused = list.focusedChild?.let(list::getChildAdapterPosition)
            ?: focusedKey.takeIf { ofLastFocus }?.let { find(it, focusedPosition) }
                ?.takeIf { layout.findViewByPosition(it) != null }
        val position = focused ?: layout.findFirstVisibleItemPosition()
        val video = shown.getOrNull(position) ?: return layout.onSaveInstanceState()
        val card = layout.findViewByPosition(position)
        val offset = card?.let { layout.getDecoratedTop(it) - list.paddingTop } ?: 0
        return bundleOf("video" to video.key, "position" to position, "offset" to offset)
    }

    override fun restoreViewportState(state: Parcelable?, layout: LinearLayoutManager) {
        if (state !is Bundle) return super.restoreViewportState(state, layout)
        val position = find(state.getString("video"), state.getInt("position"))
        if (position >= 0) layout.scrollToPositionWithOffset(position, state.getInt("offset"))
    }
}
