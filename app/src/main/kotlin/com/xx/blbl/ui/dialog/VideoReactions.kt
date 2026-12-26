package com.xx.blbl.ui.dialog

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.platform.fillIds

/** What the user did with a video. [show] runs after every change. */
class VideoReactions(
    private val context: Context,
    private val given: VideoModel,
    private val show: (VideoReactions) -> Unit
) {
    var liked = false
        private set
    var coined = false
        private set
    var kept = false
        private set

    private val network = AppController.network()

    /** Collections send the number under another name. */
    private val video
        get() = given.apply {
            if (aid == 0L) aid = id
            fillIds()
        }

    fun check() {
        network.hasLike(video.aid, video.bvid, checked<Int> { liked = it == 1 })
        network.hasCollection(
            video.aid,
            video.bvid,
            checked<CheckFavoriteModel> { kept = it?.favoured == true }
        )
        network.hasGiveCoin(
            video.aid,
            video.bvid,
            checked<CheckGiveCoinModel> { coined = it?.multiply in 1..2 }
        )
    }

    private fun <T> checked(change: (T?) -> Unit) = answer<BaseResponse<T>> { response ->
        change(response?.data)
        show(this)
    }

    fun like() = network.like(video.aid, video.bvid, if (liked) 2 else 1, done { liked = !liked })

    fun giveCoin() {
        if (!coined) giveCoins(Look.prefs(context).getInt("giveCoinNumber", 2))
    }

    /** Asks how many. */
    fun chooseCoins() {
        var amount = 2
        AlertDialog.Builder(context)
            .setTitle(R.string.give_coin)
            .setSingleChoiceItems(R.array.give_coin_number, 1) { _, index -> amount = index + 1 }
            .setPositiveButton(R.string.confirm) { _, _ -> giveCoins(amount) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun giveCoins(amount: Int) = network.giveCoin(
        video.aid,
        video.bvid,
        amount,
        done {
            coined = true
            liked = true
        }
    )

    fun keep() = keepIn("${AppController.state().defaultFavoriteId}", !kept)

    /** Asks which folders. */
    fun chooseFolders() = network.getFavoriteFolders(
        AppController.state().userId,
        answer(::sayFailure) { response: BaseResponse<FavoriteFoldersWrapper>? ->
            ApiFailure.fromResponse(response)?.let(::sayFailure)
            val folders = response?.data?.list.orEmpty()
            if (folders.isNotEmpty()) choose(folders, !kept)
        }
    )

    private fun choose(folders: List<FavoriteFolderModel>, add: Boolean) {
        val names = folders.map { it.title }.toTypedArray()
        val chosen = BooleanArray(folders.size) { it == 0 }
        AlertDialog.Builder(context)
            .setTitle(R.string.collection)
            .setMultiChoiceItems(names, chosen) { _, index, checked -> chosen[index] = checked }
            .setPositiveButton(R.string.confirm) { _, _ ->
                val ids = folders.filterIndexed { index, _ -> chosen[index] }
                if (ids.isNotEmpty()) keepIn(ids.joinToString(",") { "${it.id}" }, add)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun keepIn(folders: String, add: Boolean) =
        network.collection(video.aid, add, folders, done { kept = !kept })

    fun doAll() {
        if (liked && coined && kept) return
        network.tripleAction(
            video.aid,
            video.bvid,
            done { result ->
                liked = liked || result?.like == true
                coined = coined || result?.coin == true
                kept = kept || result?.fav == true
                if (!liked || !coined || !kept) {
                    UiSupport.toast(context, context.getString(R.string.triple_incomplete))
                }
            }
        )
    }

    /** An answer that changes something, or says why it did not. */
    private fun <T> done(change: (T?) -> Unit) = answer<BaseResponse<T>>(::sayFailure) { response ->
        if (response?.code == 0) {
            change(response.data)
            show(this)
        } else {
            sayFailure(ApiFailure.fromResponse(response))
        }
    }

    private fun sayFailure(error: Throwable?) =
        UiSupport.toast(context, RequestMessages.error(context, error))
}
