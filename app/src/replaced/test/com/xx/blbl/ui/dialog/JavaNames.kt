@file:Suppress("UNCHECKED_CAST", "ktlint:standard:function-naming")

package com.xx.blbl.ui.dialog

import android.content.Context
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.adapter.ItemClickCallback

/* See the file of the same name in com.xx.blbl.playback. */

/** What the player does to open the dialog. */
internal fun VideoActionsDialog(context: Context, video: VideoModel) =
    VideoActionsDialog(context).apply {
        f12042L = video
        val network = j()
        val liked = VideoActionCallback(this, 1) as NetResultCallback<BaseResponse<Int>>
        val kept =
            FavoriteActionCallback(this, 0) as NetResultCallback<BaseResponse<CheckFavoriteModel>>
        val coined =
            VideoActionCallback(this, 0) as NetResultCallback<BaseResponse<CheckGiveCoinModel>>
        network.hasLike(video.aid, video.bvid, liked)
        network.hasCollection(video.aid, video.bvid, kept)
        network.hasGiveCoin(video.aid, video.bvid, coined)
    }

internal fun OwnerDialog(
    context: Context,
    owner: OwnerModel,
    playing: VideoModel?,
    open: (VideoModel) -> Unit
) = OwnerDialog(context).apply {
    bindOwner(owner, playing)
    f12067x.d = ItemClickCallback { _, index -> open(f12067x.f10342b[index] as VideoModel) }
}
