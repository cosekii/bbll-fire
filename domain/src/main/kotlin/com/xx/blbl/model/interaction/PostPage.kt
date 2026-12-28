package com.xx.blbl.model.interaction

import com.xx.blbl.model.video.VideoModel
import java.io.Serializable

/** One page of what the followed uploaders posted, as Bilibili sends it. */
class PostPage : Serializable {
    private val items: List<Post?>? = null

    /** Where the next page starts. */
    var offset: String? = null

    var has_more = false

    /** Only text and pictures: videos have a list of their own. */
    fun posts(): List<Post> = items.orEmpty().filterNotNull()
        .filter { it.text().isNotEmpty() || it.pictures().isNotEmpty() }

    class Post : Serializable {
        var id_str: String? = null

        /** Where its comments are. */
        var basic: Basic? = null
        private val modules: Modules? = null

        /** The post or video that this one forwards. */
        private val orig: Post? = null
        private val major get() = modules?.module_dynamic?.major
        private val opus get() = major?.opus

        fun author() = modules?.module_author?.name

        fun time() = modules?.module_author?.pub_ts ?: 0

        fun title() = opus?.title.orEmpty()

        /** Of an article only the beginning. */
        fun text(): String {
            if (orig == null) return opus?.summary?.text.orEmpty().trim()
            val from = orig.author()?.let { " @$it" }.orEmpty()
            val words =
                listOf(orig.title(), orig.video()?.title, orig.text(), orig.major?.none?.tips)
            val original = words.filterNot { it.isNullOrEmpty() }.joinToString("\n")
            return "${modules?.module_dynamic?.desc?.text.orEmpty()}\n转发$from：$original".trim()
        }

        fun pictures(): List<String> =
            orig?.pictures() ?: opus?.pics.orEmpty().mapNotNull { it?.url }

        /** The video that this post forwards. */
        fun forwardedVideo() = orig?.video()

        /** The first picture, or that of the forwarded video. */
        fun cover() = pictures().firstOrNull() ?: forwardedVideo()?.cover

        private fun video() = major?.archive?.let {
            VideoModel().apply {
                aid = it.aid
                bvid = it.bvid
                title = it.title
                cover = it.cover
            }
        }
    }

    class Basic : Serializable {
        var comment_id_str: String? = null

        var comment_type = 0
    }

    private class Modules : Serializable {
        val module_author: Author? = null
        val module_dynamic: Content? = null
    }

    private class Author : Serializable {
        val name: String? = null
        val pub_ts = 0L
    }

    private class Content : Serializable {
        /** What a forwarding post adds. */
        val desc: Summary? = null
        val major: Major? = null
    }

    private class Major : Serializable {
        val opus: Opus? = null
        val archive: Archive? = null

        /** Stands for a deleted post. */
        val none: Gone? = null
    }

    /** Its counts are texts such as "1.2万", unlike those of a [VideoModel]. */
    private class Archive : Serializable {
        val aid = 0L
        val bvid: String? = null
        val title: String? = null
        val cover: String? = null
    }

    private class Gone : Serializable {
        val tips: String? = null
    }

    private class Opus : Serializable {
        val title: String? = null
        val summary: Summary? = null
        val pics: List<Picture?>? = null
    }

    private class Summary : Serializable {
        val text: String? = null
    }

    private class Picture : Serializable {
        val url: String? = null
    }
}
