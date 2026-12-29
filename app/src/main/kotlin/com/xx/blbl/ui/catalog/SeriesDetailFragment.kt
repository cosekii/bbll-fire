package com.xx.blbl.ui.catalog

import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodeProgressModel
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.playback.MediaHosts
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult

/** A series: what it is, its episodes, what belongs to it and its other seasons. */
class SeriesDetailFragment : BaseScreenFragment() {
    private val rows = SeriesDetailAdapter { list?.smoothScrollToPosition(0) }
    private var list: RecyclerView? = null

    override fun layoutResource() = R.layout.fragment_series_detail

    override fun bindScreen(view: View) {
        val back: View = view.findViewById(R.id.button_back_1)
        back.setOnClickListener { hostActivity()?.goBack() }
        list = view.findViewById<RecyclerView>(R.id.recyclerView).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = rows
            itemAnimator = null
            scrollWithHeader(back, this)
        }
        MediaHosts.connect()
        reloadContent()
    }

    override fun reloadContent() {
        setLoading(true)
        AppController.network().getVideoEpisodes(
            arguments?.getLong("seasonId"),
            arguments?.getLong("episodeId"),
            ScreenResult.bind(
                this,
                { answer: Base2Response<EpisodesDetailModel> ->
                    setLoading(false)
                    answer.result?.let {
                        showContent()
                        rows.show(it)
                    }
                },
                { error ->
                    setLoading(false)
                    showError(RequestMessages.error(requireContext(), error))
                }
            )
        )
    }

    /** "playEpisode|id|milliseconds|number", from the player. */
    override fun onMessageEvent(event: String) {
        val values = event.split('|')
        if (values.size != 4 || values[0] != "playEpisode") return
        val progress = EpisodeProgressModel().apply {
            last_ep_id = values[1].toLongOrNull() ?: return
            last_time = (values[2].toLongOrNull() ?: return) / 1000
            last_ep_index = values[3]
        }
        rows.showProgress(progress)
    }

    override fun releaseScreenView() {
        list?.adapter = null
        list = null
        super.releaseScreenView()
    }
}
