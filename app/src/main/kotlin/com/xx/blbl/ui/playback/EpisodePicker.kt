package com.xx.blbl.ui.playback

import android.content.Context
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatDialog
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.focusSettingRow
import com.xx.blbl.playback.PlaybackCoordinator

/** Lists the parts, the collection or the series that the video belongs to. */
internal class EpisodePicker(
    private val page: PlaybackFragment,
    private val groups: Map<String, List<*>>
) : AppCompatDialog(page.requireContext(), R.style.DialogTheme) {
    private val state: PlaybackCoordinator = page.coordinator
    private val list: RecyclerView
    private val column: LinearLayout
    private val topTitle: TextView
    private val origin: View?
    private val fromBar: Boolean
    private var picked = false

    init {
        val view = page.playerView
        origin = view?.rootView?.findFocus()
        val bar = view?.appController
        fromBar = origin != null && bar != null &&
            generateSequence(origin) { it.parent as? View }.contains(bar)
        view?.hideController()
        Look.apply(context)
        RecyclerFocus.catchUpIn(this)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        // By resource: inflating it without a parent drops the size set on its root.
        setContentView(R.layout.dialog_choose_episode)
        list = checkNotNull(findViewById(R.id.recyclerView))
        column = checkNotNull(findViewById(R.id.episode_groups))
        topTitle = checkNotNull(findViewById(R.id.top_title))
        refreshTitle()
        val frame = list.parent as View
        frame.clipToOutline = true
        // A few parts fit one below the other, with the whole width for their titles.
        val oneColumn = groups.size > 1 || groups.values.first().size <= 5
        list.layoutManager = EpisodeRows(page.requireContext(), if (oneColumn) 1 else 2)
        if (!oneColumn) {
            list.addItemDecoration(object : RecyclerView.ItemDecoration() {
                override fun getItemOffsets(
                    outRect: Rect,
                    view: View,
                    parent: RecyclerView,
                    state: RecyclerView.State
                ) {
                    if (parent.getChildAdapterPosition(view) % 2 == 0) outRect.right = Look.px(8)
                }
            })
        }
        // The height must not change with the group under the focus.
        if (groups.size > 1) frame.minimumHeight = Look.px(615)
        (column.parent as View).isVisible = groups.size > 1
    }

    internal fun refreshTitle() {
        val title = state.collection?.title?.takeIf { it.isNotBlank() }
            ?: state.video?.title?.takeIf { it.isNotBlank() }
        topTitle.text = title.orEmpty()
        topTitle.isVisible = title != null
    }

    override fun onStop() {
        if (page.episodePicker === this) page.episodePicker = null
        // After the window goes away focus belongs to the page again.
        page.playerView?.post { restoreFocus() }
        super.onStop()
    }

    private fun restoreFocus() {
        val view = page.playerView ?: return
        if (!page.isOpen) return
        if (picked) {
            view.requestFocus()
            return
        }
        if (fromBar) view.showController()
        if (origin?.requestFocus() == true) return
        if (fromBar) view.appController.restoreActionFocus() else view.requestFocus()
    }

    /** Fills the list; the dialog has to be on the screen to take the focus. */
    fun fill() {
        val rows = groups.map { (name, entries) -> addGroup(name, entries) }
        val playing = groups.values.indexOfFirst {
            it.first() is VideoPvModel || state.currentEpisodeIndex(it) >= 0
        }.coerceAtLeast(0)
        val entries = groups.values.elementAt(playing)
        select(rows[playing], entries)
        focus(entries)
    }

    private class EpisodeRows(context: Context, span: Int) : GridLayoutManager(context, span) {
        override fun isAutoMeasureEnabled(): Boolean = false

        override fun onMeasure(
            recycler: RecyclerView.Recycler,
            state: RecyclerView.State,
            widthSpec: Int,
            heightSpec: Int
        ) {
            // ConstraintLayout measures wrap_content with temporary heights; running layout from
            // onMeasure would re-anchor the focused row mid-scroll and break whole-row steps.
            val rows = (itemCount + spanCount - 1) / spanCount
            val wantHeight = rows * Look.px(94) + paddingTop + paddingBottom
            setMeasuredDimension(
                View.resolveSize(minimumWidth, widthSpec),
                View.resolveSize(wantHeight, heightSpec)
            )
        }
    }

    private fun addGroup(name: String, entries: List<*>): View {
        val row = LayoutInflater.from(context)
            .inflate(R.layout.cell_episode_group, column, false) as TextView
        row.text = name.trim()
        row.setOnFocusChangeListener { _, focused ->
            if (focused && !row.isSelected) select(row, entries)
        }
        row.setOnClickListener { focus(entries) }
        column.addView(row)
        return row
    }

    private fun focus(entries: List<*>) = focusSettingRow(
        list,
        state.currentEpisodeIndex(entries).coerceAtLeast(0),
        rowHeight = Look.px(94)
    )

    private fun select(row: View, entries: List<*>) {
        column.children.forEach { it.isSelected = it === row }
        val current = state.currentEpisodeIndex(entries)
        list.adapter = EpisodeListAdapter(entries, current) { chosen ->
            // Closing the dialog would go on with the old episode until the new one arrives.
            picked = true
            page.forget(this)
            state.playEpisode(chosen)
            dismiss()
        }
        focusSettingRow(
            list,
            current.coerceAtLeast(0),
            rowHeight = Look.px(94),
            requestFocus = false
        )
    }
}
