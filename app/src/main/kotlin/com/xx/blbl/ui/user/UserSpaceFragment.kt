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

private const val COLUMNS = 4
private const val PAGE = 20
private const val PREFETCH = 12

private val VideoModel.year
    get() = Calendar.getInstance().apply { timeInMillis = pubdate * 1000 }.get(Calendar.YEAR)

/** A user and their videos. */
class UserSpaceFragment : BaseScreenFragment() {
    private val videos = CardAdapter(::VideoCard, ::openVideo).apply { setHasLoadMoreRow(false) }
    private val header = Header()
    private var layout: GridLayoutManager? = null
    private var page = 1
    private var first = 1
    private var lastPage = 1
    private var newest = 0
    private var year: Int? = null
    private var search = 0
    private var loading = false
    private var hasMore = false
    private val noVideos: TextView? get() = view?.findViewById(R.id.text_no_videos)
    private val user get() = arguments?.getString("mid").orEmpty()

    override fun layoutResource() = R.layout.fragment_series_detail

    override fun bindScreen(view: View) {
        val back: View = view.findViewById(R.id.button_back_1)
        back.setOnClickListener { hostActivity()?.goBack() }
        // The first row of videos is nearer.
        back.nextFocusRightId = R.id.button_follow
        val rows = Grid(requireContext())
        rows.downAtEnd = Runnable(::loadMore)
        layout = rows
        view.findViewById<RecyclerView>(R.id.recyclerView).run {
            setPadding(Look.px(60), 0, Look.px(60), Look.px(60))
            clipToPadding = false
            layoutManager = rows
            adapter = ConcatAdapter(header, videos)
            itemAnimator = null
            scrollWithHeader(back, this)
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

    /** Shows the videos from the newest one, or from the newest one of the chosen year. */
    private fun start() {
        search++
        first = 1
        setLoading(true)
        if (year == null) load(1) else seek(1, lastPage)
    }

    /** The videos come newest first: halves the pages until the one where the year begins. */
    private fun seek(low: Int, high: Int) {
        if (low >= high) {
            first = low
            return load(low)
        }
        val middle = (low + high) / 2
        ask(middle) {
            val oldest = it.lastOrNull()?.year ?: 0
            if (oldest > checkNotNull(year)) seek(middle + 1, high) else seek(low, middle)
        }
    }

    private fun load(next: Int) = ask(next) { found ->
        page = next
        setLoading(false)
        val shown = found.filter { year == null || it.year == year }
        hasMore = found.isNotEmpty() && (year == null || found.last().year == year)
        noVideos?.isVisible = next == first && shown.isEmpty()
        noVideos?.setText(if (year == null) R.string.no_videos else R.string.no_videos_in_year)
        if (next > first) {
            videos.appendItems(shown)
        } else if (shown.isNotEmpty()) {
            videos.replaceItems(shown)
        }
        if (next == 1) newest = found.firstOrNull()?.year ?: 0
        view?.findViewById<TextView>(R.id.button_years)?.let(::showYears)
    }

    private fun showYears(button: TextView) {
        button.isVisible = lastPage > 1
        button.text = year?.let(::nameOf) ?: getString(R.string.any_time)
        button.setOnClickListener {
            // Leaving now would leave the page empty.
            if (loading && videos.items.isEmpty()) return@setOnClickListener
            // The next page may be on its way: it is asked for again later.
            search++
            setLoading(true)
            ask(lastPage) {
                setLoading(false)
                chooseYear((it.lastOrNull()?.year ?: newest)..newest)
            }
        }
    }

    private fun nameOf(year: Int) = getString(R.string.year_, year)

    private fun chooseYear(known: IntRange) {
        val years = listOf(null) + known.reversed()
        val names = years.map { it?.let(::nameOf) ?: getString(R.string.any_time) }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.publish_time)
            .setSingleChoiceItems(names.toTypedArray(), years.indexOf(year)) { dialog, position ->
                dialog.dismiss()
                year = years[position]
                videos.replaceItems(emptyList())
                hasMore = false
                noVideos?.isVisible = false
                start()
            }
            .show()
    }

    /** Asks for a page, and forgets the answer when another year was chosen since. */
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
