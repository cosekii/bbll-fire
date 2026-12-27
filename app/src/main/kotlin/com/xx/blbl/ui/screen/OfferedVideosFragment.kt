package com.xx.blbl.ui.screen

import androidx.appcompat.app.AlertDialog
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.Blocked
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.card.VideosAdapter

/** The user blocked something. */
const val BLOCKED = "blocked"

/** Videos that the server picks. The user can block some of them. */
abstract class OfferedVideosFragment : PagedListFragment<VideoModel>() {
    override fun createAdapter() = VideosAdapter()

    override fun wanted(items: List<VideoModel>) = Blocked.allowed(items)

    override fun onMessageEvent(event: String) {
        if (event == BLOCKED) dropUnwanted()
    }

    override fun askOnLongPress(item: VideoModel): Boolean {
        val owner = item.owner?.takeIf { !it.mid.isNullOrEmpty() } ?: return false
        AlertDialog.Builder(requireContext())
            .setTitle("不再推荐“${owner.name.orEmpty().ifEmpty { owner.mid }}”的视频？")
            .setNegativeButton("取消", null)
            .setPositiveButton("屏蔽") { _, _ ->
                Blocked.add(owner)
                ScreenEvents.post(BLOCKED)
                UiSupport.toast(requireContext(), "已屏蔽，可以在设置里恢复")
            }
            .show()
        return true
    }
}
