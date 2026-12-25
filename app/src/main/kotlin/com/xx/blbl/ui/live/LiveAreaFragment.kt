package com.xx.blbl.ui.live

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.live.LiveRoomItem
import com.xx.blbl.network.response.LiveCategoryDetailListWrapper
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 20

/** The rooms of one area. */
class LiveAreaFragment : PagedListFragment<LiveRoomItem>() {
    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::LiveRoomCard) { context, room, _ ->
        openRoom(context, room)
    }

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(arguments?.getString("title"))
        setHasMore(false)
    }

    override fun loadPage(page: Int) = load(page, {
        val area = requireArguments()
        AppController.network()
            .getLiveCategoryDetailList(
                area.getLong("areaId"),
                area.getLong("areaParentId"),
                page,
                it
            )
    }, { error ->
        val context = requireContext()
        if (page == 1) {
            showNetworkError()
        } else {
            UiSupport.toast(context, RequestMessages.error(context, error))
        }
    }) { answer: LiveCategoryDetailListWrapper? ->
        val rooms = answer?.list.orEmpty()
        val count = answer?.count ?: 0
        // Some areas come without a count.
        val more = if (count > 0) page * PAGE < count else rooms.size >= PAGE
        showItems(page, rooms, more && rooms.isNotEmpty())
        if (page == 1 && rooms.isNotEmpty()) RecyclerFocus.request(checkNotNull(recyclerView), 0)
    }
}
