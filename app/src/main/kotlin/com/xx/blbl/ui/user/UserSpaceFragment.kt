package com.xx.blbl.ui.user

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.VideoCard
import com.xx.blbl.ui.card.openVideo
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager
import java.util.Calendar
import kotlin.math.abs

private const val COLUMNS = 4
private const val PAGE = 20
private const val PREFETCH = 12

/** Months are counted from the year 0. */
private val VideoModel.month
    get() = Calendar.getInstance().run {
        timeInMillis = pubdate * 1000
        get(Calendar.YEAR) * 12 + get(Calendar.MONTH)
    }

private fun cardBelowInRow(button: View, cards: List<View>): View? {
    val center = centerXInWindow(button)
    return cards.firstOrNull {
        val r = cardFrame(it)
        center in r.left..r.right
    } ?: cards.firstOrNull()
}

private fun centerXInWindow(view: View): Int {
    val r = cardFrame(view)
    return (r.left + r.right) / 2
}

/** Layout bounds in window coordinates, ignoring the focus scale animation. */
private fun cardFrame(view: View): Rect {
    var left = 0
    var top = 0
    var current: View? = view
    while (current != null) {
        left += current.left
        top += current.top
        val parent = current.parent as? View
        if (parent != null) {
            left -= parent.scrollX
            top -= parent.scrollY
        }
        current = parent
    }
    return Rect(left, top, left + view.width, top + view.height)
}

/** A user and their videos. */
class UserSpaceFragment : BaseScreenFragment() {
    private val videos = CardAdapter(::VideoCard, ::openVideo).apply { setHasLoadMoreRow(false) }
    private val header = Header()
    private var layout: GridLayoutManager? = null
    private var page = 1
    private var first = 1
    private var lastPage = 1
    private var newest = 0
    private var months: IntRange? = null
    private var search = 0
    private var loading = false
    private var hasMore = false
    private val noVideos: TextView? get() = view?.findViewById(R.id.text_no_videos)
    private val user get() = arguments?.getString("mid").orEmpty()

    override fun layoutResource() = R.layout.fragment_series_detail

    override fun bindScreen(view: View) {
        val rows = Grid(requireContext())
        rows.downAtEnd = Runnable(::loadMore)
        layout = rows
        view.findViewById<RecyclerView>(R.id.recyclerView).run {
            setPadding(Look.px(60), 0, Look.px(60), Look.px(60))
            clipToPadding = false
            layoutManager = rows
            adapter = ConcatAdapter(header, videos)
            itemAnimator = null
            addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) = loadMore()
                }
            )
        }
        start()
    }

    /** The user at the top, as wide as the page. */
    private class Grid(context: Context) : WrapContentGirdLayoutManager(context, COLUMNS) {
        init {
            spanSizeLookup = object : SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (position == 0) COLUMNS else 1
            }
        }

        /** Focus on the follow button shows the whole header, not only the button. */
        override fun requestChildRectangleOnScreen(
            parent: RecyclerView,
            child: View,
            rect: Rect,
            immediate: Boolean,
            focusedChildVisible: Boolean
        ): Boolean {
            if (getPosition(child) == 0) rect.set(0, 0, child.width, child.height)
            return super.requestChildRectangleOnScreen(
                parent,
                child,
                rect,
                immediate,
                focusedChildVisible
            )
        }

        override fun onInterceptFocusSearch(focused: View, direction: Int): View? {
            val item = findContainingItemView(focused)
                ?: return super.onInterceptFocusSearch(focused, direction)
            val position = getPosition(item)
            val buttons = headerButtons()
            if (position == 0) {
                val bar = item.findViewById<ViewGroup>(R.id.view_buttons)
                    ?: return super.onInterceptFocusSearch(focused, direction)
                if (focused.parent !== bar || focused !in buttons) {
                    return super.onInterceptFocusSearch(focused, direction)
                }
                val index = buttons.indexOf(focused)
                return when (direction) {
                    View.FOCUS_LEFT -> buttons.getOrElse(index - 1) { focused }
                    View.FOCUS_RIGHT -> buttons.getOrElse(index + 1) { focused }
                    View.FOCUS_UP -> focused
                    View.FOCUS_DOWN -> cardBelowInRow(focused, firstRowCards()) ?: focused
                    else -> super.onInterceptFocusSearch(focused, direction)
                }
            }
            if (position in 1..COLUMNS && direction == View.FOCUS_UP && buttons.isNotEmpty()) {
                val center = centerXInWindow(focused)
                return buttons.minBy { abs(centerXInWindow(it) - center) }
            }
            return super.onInterceptFocusSearch(focused, direction)
        }

        private fun headerButtons(): List<View> {
            val header = (0 until childCount).mapNotNull { getChildAt(it) }
                .firstOrNull { getPosition(it) == 0 } ?: return emptyList()
            val bar = header.findViewById<ViewGroup>(R.id.view_buttons) ?: return emptyList()
            return (0 until bar.childCount).map { bar.getChildAt(it) }.filter { it.isVisible }
        }

        private fun firstRowCards(): List<View> = (0 until childCount).mapNotNull { getChildAt(it) }
            .filter { getPosition(it) in 1..COLUMNS && it.isVisible }
            .sortedBy { getPosition(it) }
    }

    private inner class Header : RecyclerView.Adapter<UserHeader>() {
        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = UserHeader(
            parent,
            user,
            arguments?.getString("name"),
            arguments?.getString("avatar")
        ) { videos.lastFocusedItem = it }

        override fun onBindViewHolder(holder: UserHeader, position: Int) {
            showYears(holder.years)
            holder.load()
        }
    }

    private fun loadMore() {
        val layout = layout ?: return
        val nearEnd = layout.itemCount <= layout.findLastVisibleItemPosition() + PREFETCH
        if (!loading && hasMore && nearEnd) load(page + 1)
    }

    override fun reloadContent() {
        showContent()
        header.notifyItemChanged(0)
        start()
    }

    /** Shows the videos from the newest one, or from the newest one of the chosen months. */
    private fun start() {
        search++
        first = 1
        setLoading(true)
        if (months == null) load(1) else seek(1, lastPage)
    }

    /** The videos come newest first: halves the pages until the one where the months begin. */
    private fun seek(low: Int, high: Int) {
        if (low >= high) {
            first = low
            return load(low)
        }
        val middle = (low + high) / 2
        ask(middle) {
            val oldest = it.lastOrNull()?.month ?: 0
            if (oldest > checkNotNull(months).last) seek(middle + 1, high) else seek(low, middle)
        }
    }

    private fun load(next: Int) = ask(next) { found ->
        page = next
        setLoading(false)
        val wanted = { video: VideoModel -> months?.contains(video.month) != false }
        val shown = found.filter(wanted)
        hasMore = found.isNotEmpty() && wanted(found.last())
        noVideos?.isVisible = next == first && shown.isEmpty()
        noVideos?.setText(if (months == null) R.string.no_videos else R.string.no_videos_then)
        if (next > first) {
            videos.appendItems(shown)
        } else if (shown.isNotEmpty()) {
            videos.replaceItems(shown)
        }
        if (next == 1) newest = found.firstOrNull()?.month ?: 0
        view?.findViewById<TextView>(R.id.button_years)?.let(::showYears)
        showContent()
    }

    private fun showYears(button: TextView) {
        button.isVisible = lastPage > 1
        button.text = months?.let(::nameOf) ?: getString(R.string.any_time)
        button.setOnClickListener {
            // Leaving now would leave the page empty.
            if (loading && videos.items.isEmpty()) return@setOnClickListener
            // The next page may be on its way: it is asked for again later.
            search++
            setLoading(true)
            ask(lastPage) {
                setLoading(false)
                chooseYear((it.lastOrNull()?.month ?: newest)..newest)
            }
        }
    }

    private fun nameOf(months: IntRange): String {
        val year = getString(R.string.year_, months.first / 12)
        return if (months.first == months.last) year + monthName(months.first) else year
    }

    private fun monthName(month: Int) = getString(R.string.month_, month % 12 + 1)

    private fun chooseYear(known: IntRange) {
        val years = (known.first / 12..known.last / 12).reversed().map { it * 12..it * 12 + 11 }
        val names = listOf(getString(R.string.any_time)) + years.map(::nameOf)
        val chosen = years.indexOfFirst { months?.first in it } + 1
        choose(getString(R.string.publish_time), names, chosen) {
            if (it == 0) show(null) else chooseMonth(years[it - 1], known)
        }
    }

    private fun chooseMonth(year: IntRange, known: IntRange) {
        val possible = year.reversed().filter(known::contains)
        if (possible.size == 1) return show(year)
        val names = listOf(getString(R.string.whole_year)) + possible.map(::monthName)
        val chosen = if (months == year) 0 else possible.indexOf(months?.first) + 1
        choose(nameOf(year), names, chosen) {
            show(if (it == 0) year else possible[it - 1]..possible[it - 1])
        }
    }

    private fun choose(title: String, names: List<String>, chosen: Int, done: (Int) -> Unit) {
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(names.toTypedArray(), chosen) { dialog, position ->
                dialog.dismiss()
                done(position)
            }
            .show()
    }

    private fun show(chosen: IntRange?) {
        months = chosen
        videos.replaceItems(emptyList())
        hasMore = false
        noVideos?.isVisible = false
        start()
    }

    /** Asks for a page, and forgets the answer when another time was chosen since. */
    private fun ask(page: Int, got: (List<VideoModel>) -> Unit) {
        val asking = search
        loading = true
        AppController.network().getUserDynamic(
            user,
            page,
            PAGE,
            ScreenResult.bind(
                this,
                { answer: BaseResponse<UserDynamicResponse> ->
                    if (asking != search) return@bind
                    loading = false
                    val total = answer.data?.page?.count ?: 0
                    // A page past the end tells of none.
                    if (total > 0) lastPage = (total + PAGE - 1) / PAGE
                    got(answer.data?.archives.orEmpty())
                },
                { error ->
                    if (asking != search) return@bind
                    loading = false
                    setLoading(false)
                    val message = RequestMessages.error(requireContext(), error)
                    if (videos.items.isEmpty()) {
                        showError(message)
                    } else {
                        UiSupport.toast(requireContext(), message)
                    }
                }
            )
        )
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (!hidden) videos.restoreFocus()
    }

    override fun releaseScreenView() {
        layout = null
        super.releaseScreenView()
    }
}
