package com.xx.blbl.platform

import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel

private const val WORDS = "blockedWords"
private const val DANMAKU_WORDS = "blockedDanmakuWords"
private const val OWNERS = "blockedOwners"

/** What the user does not want to be offered. The user's own lists and the search ignore it. */
object Blocked {
    private val prefs get() = Look.prefs(AppController.instance())

    /** Any of them in a title hides the video. */
    var words: List<String>
        get() = saved(WORDS)
        set(value) = save(WORDS, value)

    /** Any of them in a line of danmaku hides the line. */
    var danmakuWords: List<String>
        get() = saved(DANMAKU_WORDS)
        set(value) = save(DANMAKU_WORDS, value)

    /** The number and the name of each one. */
    var owners: List<Pair<String, String>>
        get() = prefs.getString(OWNERS, "").orEmpty().lines().filter { it.isNotEmpty() }
            .map { it.substringBefore(' ') to it.substringAfter(' ') }
        set(value) = prefs.edit {
            putString(OWNERS, value.joinToString("\n") { (mid, name) -> "$mid $name" })
        }

    private fun saved(key: String) = prefs.getString(key, "").orEmpty().split(',', '，', '、')
        .map { it.trim() }.filter { it.isNotEmpty() }

    private fun save(key: String, words: List<String>) =
        prefs.edit { putString(key, words.joinToString("，")) }

    fun add(owner: OwnerModel) {
        val mid = owner.mid.orEmpty()
        owners = owners.filter { it.first != mid } + (mid to owner.name.orEmpty())
    }

    fun allowed(videos: List<VideoModel>): List<VideoModel> {
        val words = words
        val mids = owners.map { it.first }.toSet()
        return videos.filter { video ->
            video.owner?.mid !in mids && !hasAny(video.title, words)
        }
    }

    /** Chinese is often spaced out to get past filters. English needs its spaces to end a word. */
    fun hasAny(text: String?, words: List<String>): Boolean {
        val line = text.orEmpty()
        val closedUp by lazy(LazyThreadSafetyMode.NONE) { line.closedUp() }
        return words.any { word ->
            val chinese = word.any { it > '\u007f' }
            line.contains(word, ignoreCase = true) ||
                (chinese && closedUp.contains(word.closedUp(), ignoreCase = true))
        }
    }

    private fun String.closedUp() = filterNot { it.isWhitespace() }
}
