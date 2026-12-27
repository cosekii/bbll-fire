package com.xx.blbl.platform

import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel

private const val WORDS = "blockedWords"
private const val OWNERS = "blockedOwners"

/** What the user does not want to be offered. The user's own lists and the search ignore it. */
object Blocked {
    private val prefs get() = Look.prefs(AppController.instance())

    /** Any of them in a title hides the video. */
    var words: List<String>
        get() = prefs.getString(WORDS, "").orEmpty().split(',', '，', '、')
            .map { it.trim() }.filter { it.isNotEmpty() }
        set(value) = prefs.edit { putString(WORDS, value.joinToString("，")) }

    /** The number and the name of each one. */
    var owners: List<Pair<String, String>>
        get() = prefs.getString(OWNERS, "").orEmpty().lines().filter { it.isNotEmpty() }
            .map { it.substringBefore(' ') to it.substringAfter(' ') }
        set(value) = prefs.edit {
            putString(OWNERS, value.joinToString("\n") { (mid, name) -> "$mid $name" })
        }

    fun add(owner: OwnerModel) {
        val mid = owner.mid.orEmpty()
        owners = owners.filter { it.first != mid } + (mid to owner.name.orEmpty())
    }

    fun allowed(videos: List<VideoModel>): List<VideoModel> {
        val words = words
        val mids = owners.map { it.first }.toSet()
        return videos.filter { video ->
            video.owner?.mid !in mids &&
                words.none { video.title.orEmpty().contains(it, ignoreCase = true) }
        }
    }
}
