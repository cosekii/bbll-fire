package com.xx.blbl.ui.dialog

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.common.GiveCoinResultModel
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.platform.fillIds

/** The refusal to like twice, which happens when the state could not be read. */
private const val ALREADY_LIKED = 65006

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

    /** Coins are on their way. A second press would give more, and they do not come back. */
    private var paying = false
    private var liking = false
    private var foldersLoading = false
    private var folderAsk = 0
    private var chooser: AlertDialog? = null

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

    fun like() {
        if (liking || !signedIn()) return
        liking = true
        val wanted = !liked
        val callback = done<Int>(ALREADY_LIKED) { liked = wanted }
        network.like(
            video.aid,
            video.bvid,
            if (wanted) 1 else 2,
            answer({
                liking = false
                callback.onFailure(it)
            }) {
                liking = false
                callback.onResponse(it)
            }
        )
    }

    fun giveCoin() {
        if (!coined) giveCoins(Look.prefs(context).getInt("giveCoinNumber", 2))
    }

    /** Asks how many. */
    fun chooseCoins() {
        var amount = 2
        chooser = AlertDialog.Builder(context)
            .setTitle(R.string.give_coin)
            .setSingleChoiceItems(R.array.give_coin_number, 1) { _, index -> amount = index + 1 }
            .setPositiveButton(R.string.confirm) { _, _ -> giveCoins(amount) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Closes its choosers and ignores folder answers still on their way. */
    fun dismiss() {
        folderAsk++
        foldersLoading = false
        chooser?.dismiss()
        chooser = null
    }

    private fun giveCoins(amount: Int) {
        if (paying || !signedIn()) return
        val answer = paid<GiveCoinResultModel> {
            coined = true
            liked = true
        }
        network.giveCoin(video.aid, video.bvid, amount, answer)
    }

    /** Into the default folder, which is the first, or out of the one that holds the video. */
    fun keep() = withFolders { folders, add ->
        when {
            add || folders.size == 1 -> keepIn(folders.take(1), folders, add)
            else -> choose(folders, add)
        }
    }

    /** Asks which folders. */
    fun chooseFolders() = withFolders(::choose)

    /** All folders to add to, or those to remove from. */
    private fun withFolders(act: (List<FavoriteFolderModel>, Boolean) -> Unit) {
        if (foldersLoading || !signedIn()) return
        foldersLoading = true
        val ask = ++folderAsk
        val add = !kept
        network.getFavoriteFolders(
            AppController.state().userId,
            video.aid,
            answer({ error ->
                if (ask != folderAsk) return@answer
                foldersLoading = false
                sayFailure(error)
            }) { response: BaseResponse<FavoriteFoldersWrapper>? ->
                if (ask != folderAsk) return@answer
                foldersLoading = false
                val refusal = ApiFailure.fromResponse(response)
                val all = response?.data?.list.orEmpty()
                if (refusal != null || all.isEmpty()) return@answer sayFailure(refusal)
                act(if (add) all else all.filter { it.fav_state == 1 }.ifEmpty { all }, add)
            }
        )
    }

    private fun choose(folders: List<FavoriteFolderModel>, add: Boolean) {
        val names = folders.map { it.title }.toTypedArray()
        val chosen = BooleanArray(folders.size) { it == 0 || !add }
        chooser = AlertDialog.Builder(context)
            .setTitle(if (add) R.string.collection else R.string.remove_from_collection)
            .setMultiChoiceItems(names, chosen) { _, index, checked -> chosen[index] = checked }
            .setPositiveButton(R.string.confirm) { _, _ ->
                val picked = folders.filterIndexed { index, _ -> chosen[index] }
                if (picked.isNotEmpty()) keepIn(picked, folders, add)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun keepIn(
        picked: List<FavoriteFolderModel>,
        offered: List<FavoriteFolderModel>,
        add: Boolean
    ) {
        val ids = picked.joinToString(",") { "${it.id}" }
        network.collection(video.aid, add, ids, done { kept = add || picked.size < offered.size })
    }

    fun doAll() {
        if (paying || !signedIn() || (liked && coined && kept)) return
        network.tripleAction(
            video.aid,
            video.bvid,
            paid { result ->
                liked = liked || result?.like == true
                coined = coined || result?.coin == true
                kept = kept || result?.fav == true
                if (!liked || !coined || !kept) {
                    UiSupport.toast(context, context.getString(R.string.triple_incomplete))
                }
            }
        )
    }

    /** An answer that changes something, or says why it did not. [same] means it was so before. */
    private fun <T> done(same: Int = 0, change: (T?) -> Unit) = answer<BaseResponse<T>>(
        ::sayFailure
    ) { response ->
        if (response?.code == 0 || response?.code == same) {
            change(response.data)
            show(this)
        } else {
            sayFailure(ApiFailure.fromResponse(response))
        }
    }

    /** [done], and coins may be given again. */
    private fun <T> paid(change: (T?) -> Unit): NetResultCallback<BaseResponse<T>> {
        paying = true
        val done = done<T>(change = change)
        return answer({
            paying = false
            done.onFailure(it)
        }) {
            paying = false
            done.onResponse(it)
        }
    }

    private fun signedIn(): Boolean {
        if (AppController.state().signedIn) return true
        UiSupport.toast(context, context.getString(R.string.need_sign_in))
        return false
    }

    private fun sayFailure(error: Throwable?) =
        UiSupport.toast(context, RequestMessages.error(context, error))
}
