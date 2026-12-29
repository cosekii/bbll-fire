package com.xx.blbl.ui.catalog

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.model.series.AllSeriesFilterModel
import com.xx.blbl.model.series.SeriesTypeEnum
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetAllSeriesWrapper
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.SeriesCard
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

private const val PAGE = 24
private const val PREFETCH = 12

/** The index of one kind of series, with its filters on the right. */
class SeriesBrowserFragment :
    BaseScreenFragment(),
    MainActivity.BackHandler {
    private var index: Index? = null

    override fun layoutResource() = R.layout.fragment_all_series

    override fun bindScreen(view: View) {
        index = Index(view, arguments?.getInt("seasonType") ?: SeriesTypeEnum.Anime.type)
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (hidden) index?.leave() else index?.comeBack()
    }

    override fun handleBack() = index?.leaveFilters() == true

    override fun releaseScreenView() {
        index?.release()
        index = null
        super.releaseScreenView()
    }

    private inner class Index(private val root: View, private val type: Int) {
        private val back: View = root.findViewById(R.id.button_back_1)
        private val list: RecyclerView = root.findViewById(R.id.recyclerView)
        private val filterList: RecyclerView = root.findViewById(R.id.recyclerViewFilter)
        private val info: View = root.findViewById(R.id.view_info)
        private val message: TextView = root.findViewById(R.id.text_info)
        private val layout = WrapContentGirdLayoutManager(requireContext(), 5)

        private var pageNumber = 1
        private var generation = 0
        private var loading = true
        private var hasMore = true
        private var awaitsFirstAnswer = true
        private var returningPosition = -1

        private val series = CardAdapter<LaneItemModel>(
            ::SeriesCard,
            { context, item, _ ->
                ScreenNavigator.openSeries(context, item.season_id, null, item.title)
            }
        )

        private val filters =
            CardAdapter<AllSeriesFilterModel>(::FilterCard, { _, filter, _ -> choose(filter) })

        init {
            val kind = SeriesTypeEnum.entries.find { it.type == type }
            root.findViewById<TextView>(R.id.text_top_title).run {
                if (kind != null) text = kind.showName
            }
            back.setOnClickListener { hostActivity()?.goBack() }
            back.post {
                if (awaitsFirstAnswer && isVisible) back.requestFocusFromTouch()
                filterList.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            }

            message.setOnClickListener {
                if (loading) return@setOnClickListener
                awaitsFirstAnswer = true
                load()
            }

            // Until the first answer, the focus of the page before would choose a lower poster.
            list.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            list.isFocusable = false
            list.itemAnimator = null
            list.layoutManager = layout
            list.adapter = series
            series.setHasLoadMoreRow(false)
            layout.widenLoadMoreRow(series)
            layout.downAtEnd = Runnable(::loadMore)
            list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) = loadMore()
            })

            filterList.isFocusable = false
            filterList.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            filterList.layoutManager = LinearLayoutManager(requireContext())
            filterList.adapter = filters
            filters.setHasLoadMoreRow(false)
            if (kind != null) filters.appendItems(SeriesFilters(requireContext(), kind).all())

            list.post(::load)
        }

        fun release() {
            RecyclerFocus.cancel(list)
            list.adapter = null
            filterList.adapter = null
        }

        private fun loadMore() {
            if (loading || !hasMore || series.items.isEmpty()) return
            if (layout.itemCount > layout.findLastVisibleItemPosition() + PREFETCH) return
            pageNumber++
            load()
        }

        private fun load() {
            val page = pageNumber
            if (page == 1) generation++
            val asked = generation
            loading = true
            series.setLoadFailed(false)
            val answered = ScreenResult.Action<BaseResponse<GetAllSeriesWrapper>> { answer ->
                if (asked == generation) {
                    loading = false
                    if (message.isFocused) back.requestFocus()
                    info.isVisible = false
                    list.isVisible = true
                    show(page, answer.data?.list)
                }
            }
            val failed = ScreenResult.Action<Throwable?> { error ->
                if (asked == generation) {
                    loading = false
                    showFailure(page, RequestMessages.error(requireContext(), error))
                }
            }
            @Suppress("UNCHECKED_CAST")
            AppController.network().getAllSeries(
                page,
                type,
                filters.items as List<AllSeriesFilterModel>,
                ScreenResult.bind(this@SeriesBrowserFragment, answered, failed)
            )
        }

        private fun show(page: Int, found: List<LaneItemModel>?) {
            if (page == 1 && found.isNullOrEmpty()) {
                showInfo(R.mipmap.empty, getString(R.string.empty_data), false)
            }
            if (found == null) return
            if (page == 1) replace(found) else series.appendItems(found)
            hasMore = found.size >= PAGE
            series.setHasLoadMoreRow(hasMore)
        }

        private fun showFailure(page: Int, reason: String) {
            if (page == 1) {
                showInfo(R.mipmap.net_error, getString(R.string.search_result_retry, reason), true)
                if (isVisible && !filterList.hasFocus()) message.requestFocus()
            } else {
                // Ask for this page again, or its titles would be missing.
                pageNumber = page - 1
                series.setLoadFailed(true)
                UiSupport.toast(requireContext(), reason)
            }
        }

        private fun showInfo(image: Int, text: String, retry: Boolean) {
            info.isVisible = true
            list.isInvisible = true // Its posters would take the focus.
            info.findViewById<ImageView>(R.id.image_info).setImageResource(image)
            message.text = text
            message.isFocusable = retry
            message.isEnabled = retry
        }

        private fun replace(found: List<LaneItemModel>) {
            val focusFirst = awaitsFirstAnswer &&
                (back.hasFocus() || list.hasFocus() || screenView?.hasFocus() == false)
            awaitsFirstAnswer = false
            returningPosition = -1
            RecyclerFocus.cancel(list)
            series.replaceItems(found)
            list.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            if (focusFirst) RecyclerFocus.request(list, 0)
        }

        fun leave() {
            val card = series.lastFocusedItem ?: return
            returningPosition = list.findContainingViewHolder(card)?.bindingAdapterPosition ?: -1
        }

        /** Later than MainActivity, which gives the focus to the page header. */
        fun comeBack() {
            val position = returningPosition
            list.post {
                val card = list.findViewHolderForAdapterPosition(position)
                when {
                    !isVisible || index !== this -> Unit
                    card != null -> card.itemView.requestFocusFromTouch()
                    position >= 0 -> RecyclerFocus.request(list, position)
                }
            }
        }

        private fun choose(filter: AllSeriesFilterModel) {
            val titles = filter.options.orEmpty().map { it.title }.toTypedArray()
            AlertDialog.Builder(requireContext())
                .setTitle(filter.title)
                .setSingleChoiceItems(titles, filter.currentSelect) { dialog, chosen ->
                    filter.currentSelect = chosen
                    filters.notifyItemChanged(filters.items.indexOf(filter))
                    dialog.dismiss()
                    pageNumber = 1
                    load()
                }
                .show()
        }

        /** Back goes from the filters to the posters first. */
        fun leaveFilters(): Boolean {
            if (!filterList.hasFocus()) return false
            if (message.isFocusable && info.isVisible) {
                message.requestFocus()
            } else {
                series.restoreFocus()
            }
            return true
        }
    }
}

/** A filter with its choice. One that is set reads brighter than one left at its default. */
private class FilterCard(parent: ViewGroup) :
    Card<AllSeriesFilterModel>(parent, R.layout.cell_series_filter) {
    override fun bind(item: AllSeriesFilterModel) {
        val colour = if (item.currentSelect > 0) R.color.tv_text else R.color.tv_text_sub
        itemView.findViewById<TextView>(R.id.text_filter).run {
            val choice = item.options?.getOrNull(item.currentSelect)?.title
            text =
                if (item.key == "order") context.getString(R.string.sorted_by, choice) else choice
            setTextColor(AppCompatResources.getColorStateList(context, colour))
        }
    }
}
