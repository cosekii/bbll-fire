package com.xx.blbl.ui.card

import android.content.Context
import com.xx.blbl.AppController
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.navigation.ScreenNavigator

internal fun playsList() =
    AppController.state().continuationMode == ContinuationPlayEnum.CurrentList.order

/** Opens the video of a card; those [after] it play too when the settings say so. */
fun openVideo(context: Context?, video: VideoModel, after: List<VideoModel>) {
    if (playsList() && after.isNotEmpty()) {
        ScreenNavigator.openPlaylist(context, video, ArrayList(after), true)
    } else {
        ScreenNavigator.openVideo(context, video, true)
    }
}

/** [openVideo] for a card of the history. */
fun openWatched(context: Context?, video: HistoryVideoModel, after: List<HistoryVideoModel>) {
    if (playsList() && after.isNotEmpty()) {
        ScreenNavigator.openHistoryPlaylist(context, video, ArrayList(after))
    } else {
        ScreenNavigator.openHistoryVideo(context, video)
    }
}
