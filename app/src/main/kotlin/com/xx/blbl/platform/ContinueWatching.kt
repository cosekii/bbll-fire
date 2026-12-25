package com.xx.blbl.platform

import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoStatModel
import org.json.JSONException
import org.json.JSONObject

/** A shorter look is not worth resuming. */
private const val MIN_PROGRESS_MS = 30_000
private val BVID = Regex("BV[0-9A-Za-z]{10}")

/** The last video of each account that was not watched to its end, kept on the TV. */
object ContinueWatching {
    private val saved get() = AppController.instance().getSharedPreferences("continue_watching", 0)
    private val key get() = "video_" + AppController.state().userId

    private fun VideoModel.playable() =
        aid > 0 && cid > 0 && (BVID.matches(bvid.orEmpty()) || (sid > 0 && epid > 0))

    @JvmStatic
    fun save(video: VideoModel?, positionMs: Long, durationMs: Long) {
        if (video?.playable() != true || positionMs < MIN_PROGRESS_MS) return
        if (durationMs <= 0 || positionMs < durationMs - 5000) {
            encode(video, positionMs)?.let { saved.edit { putString(key, it) } }
        } else if (load()?.let { it.aid == video.aid && it.cid == video.cid } == true) {
            saved.edit { remove(key) }
        }
    }

    /** Only what it takes to play it again: a whole series would not fit into a saved state. */
    @JvmStatic
    fun encode(video: VideoModel?, positionMs: Long): String? {
        if (video?.playable() != true) return null
        val json = JSONObject()
            .put("aid", video.aid).put("cid", video.cid).put("bvid", video.bvid)
            .put("sid", video.sid).put("epid", video.epid)
            .put("title", video.title).put("pic", video.pic)
            .put("duration", video.duration).put("progress", positionMs)
            .put("pubdate", if (video.pubdate != 0L) video.pubdate else video.pub_time)
        video.owner?.let { json.put("mid", it.mid).put("owner", it.name).put("face", it.face) }
        video.stat?.let { json.put("views", it.view) }
        return json.toString()
    }

    @JvmStatic
    fun load(): VideoModel? =
        decode(saved.getString(key, ""))?.takeIf { it.progress >= MIN_PROGRESS_MS }

    @JvmStatic
    fun decode(text: String?): VideoModel? = try {
        text?.let { read(JSONObject(it)) }?.takeIf { it.playable() }
    } catch (unreadable: JSONException) {
        null
    }

    private fun read(json: JSONObject) = VideoModel().apply {
        aid = json.getLong("aid")
        cid = json.getLong("cid")
        bvid = json.getString("bvid")
        sid = json.optLong("sid")
        epid = json.optLong("epid")
        title = json.getString("title")
        pic = json.optString("pic")
        duration = json.optLong("duration")
        progress = json.getLong("progress")
        pubdate = json.optLong("pubdate")
        if (json.optString("mid").isNotEmpty()) {
            owner = OwnerModel().apply {
                mid = json.getString("mid")
                name = json.optString("owner")
                face = json.optString("face")
            }
        }
        if (json.optLong("views") > 0) {
            stat = VideoStatModel().apply { view = json.getLong("views") }
        }
    }
}
