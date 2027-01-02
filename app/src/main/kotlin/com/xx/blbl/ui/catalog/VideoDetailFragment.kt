package com.xx.blbl.ui.catalog

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.graphics.drawable.toDrawable
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.Blocked
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.fillIds
import com.xx.blbl.playback.MediaHosts
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult

/** A video: what it is, its parts, the collection it is in and videos like it. */
class VideoDetailFragment : BaseScreenFragment() {
    private lateinit var video: VideoModel
    private lateinit var rows: VideoDetailAdapter
    private var list: RecyclerView? = null

    override fun layoutResource() = R.layout.fragment_series_detail

    @Suppress("DEPRECATION", "UNCHECKED_CAST")
    override fun initializeScreen(state: Bundle?) {
        super.initializeScreen(state)
        video = arguments?.getSerializable("model") as? VideoModel ?: VideoModel()
        video.fillIds()
        val after = arguments?.getSerializable("list") as? List<VideoModel>
        rows = VideoDetailAdapter(video, after) { list?.smoothScrollToPosition(0) }
    }

    override fun bindScreen(view: View) {
        list = view.findViewById<RecyclerView>(R.id.recyclerView).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = rows
            itemAnimator = null
        }
        MediaHosts.connect()
        load()
    }

    /** Scrim under the transparent classic list; opaque tvBase covers it in dark and light themes. */
    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        val colors = view.context.obtainStyledAttributes(intArrayOf(R.attr.tvSettingsScrim))
        val scrim = colors.getColor(0, 0)
        colors.recycle()
        view.background = scrim.toDrawable()
    }

    override fun reloadContent() {
        showContent()
        load()
    }

    private fun load() {
        setLoading(true)
        AppController.network().getVideoDetail(
            video.aid,
            video.bvid,
            ScreenResult.bind(
                this,
                { answer: BaseResponse<VideoDetailModel> ->
                    setLoading(false)
                    answer.data?.let(::show)
                },
                { error ->
                    setLoading(false)
                    val message = RequestMessages.error(requireContext(), error)
                    if (RequestMessages.limited(error) && isKnown()) {
                        showKnown()
                        Toasts.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                    } else {
                        showError(message)
                    }
                }
            )
        )
    }

    private fun show(detail: VideoDetailModel) {
        detail.view?.owner?.let { video.owner = it }
        detail.view?.staff?.let { video.staff = it }
        detail.related = detail.related?.let(Blocked::allowed)
        rows.show(detail)
        showContent()
    }

    private fun isKnown() = !video.title.isNullOrEmpty() && !video.pic.isNullOrEmpty()

    /** The video can still play without its details, so show what the card already knew. */
    private fun showKnown() {
        val known = VideoModel()
        known.title = video.title
        known.pic = video.pic
        known.owner = video.owner
        known.staff = video.staff
        show(VideoDetailModel().apply { view = known })
    }

    /** "playUgc|aid|cid|milliseconds", from the player. */
    override fun onMessageEvent(event: String) {
        val values = event.split('|')
        if (values.size != 4 || values[0] != "playUgc") return
        val (aid, cid, progress) = values.drop(1).map { it.toLongOrNull() ?: return }
        if (aid != video.aid) return
        video.cid = cid
        video.progress = progress
        rows.showProgress()
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (hidden) dismissReactions()
    }

    override fun screenStopped() {
        dismissReactions()
        super.screenStopped()
    }

    override fun releaseScreenView() {
        dismissReactions()
        list?.adapter = null
        list = null
        super.releaseScreenView()
    }

    private fun dismissReactions() {
        (list?.findViewHolderForAdapterPosition(0) as? VideoHeader)?.dismissReactions()
    }
}
