package com.xx.blbl.ui.user

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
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

private const val COLUMNS = 4
private const val PAGE = 20
private const val PREFETCH = 12

/** A user and their videos. */
class UserSpaceFragment : BaseScreenFragment() {
    private val videos = CardAdapter(::VideoCard, ::openVideo).apply { setHasLoadMoreRow(false) }
    private val header = Header()
    private var layout: GridLayoutManager? = null
    private var page = 1
    private var loading = false
    private var hasMore = false
    private val noVideos: View? get() = view?.findViewById(R.id.text_no_videos)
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
        load()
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

        override fun onBindViewHolder(holder: UserHeader, position: Int) = holder.load()
    }

    private fun loadMore() {
        val layout = layout ?: return
        val nearEnd = layout.itemCount <= layout.findLastVisibleItemPosition() + PREFETCH
        if (loading || !hasMore || !nearEnd) return
        page++
        load()
    }

    override fun reloadContent() {
        showContent()
        header.notifyItemChanged(0)
        load()
    }

    private fun load() {
        loading = true
        if (page == 1) setLoading(true)
        AppController.network().getUserDynamic(
            user,
            page,
            PAGE,
            ScreenResult.bind(
                this,
                { answer: BaseResponse<UserDynamicResponse> ->
                    loading = false
                    setLoading(false)
                    noVideos?.isVisible = page == 1 && answer.data?.archives.isNullOrEmpty()
                    answer.data?.archives?.let {
                        hasMore = it.isNotEmpty()
                        if (page > 1) {
                            videos.appendItems(it)
                        } else if (hasMore) {
                            videos.replaceItems(it)
                        }
                    }
                },
                { error ->
                    loading = false
                    setLoading(false)
                    val message = RequestMessages.error(requireContext(), error)
                    if (page > 1) page--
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
