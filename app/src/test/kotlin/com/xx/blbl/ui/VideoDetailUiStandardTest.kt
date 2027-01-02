package com.xx.blbl.ui

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.catalog.VideoDetailFragment
import com.xx.blbl.ui.view.AmbientBackground
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Video detail page against STANDARD U1, U3, U6, U7 and U9 (contrast >= 4.5). */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VideoDetailUiStandardTest : UiStandardTestBase() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun openDetail(theme: Int): Pair<VideoDetailFragment, View> {
        useTheme(theme)
        val known = VideoModel().apply {
            aid = 1
            bvid = "BV1"
            cid = 11
            title = "视频详情标题"
            pic = "//cover"
        }
        val page = show(
            VideoDetailFragment().apply { arguments = bundleOf("model" to known) }
        )
        val view = """"View":{"aid":1,"bvid":"BV1","cid":11,"title":"视频详情标题文字",
            "pic":"//cover","pubdate":1700000000,
            "desc":"这是一段视频简介正文内容，用来检查对比度与字号在亮背景下是否清晰。",
            "owner":{"mid":"3","name":"UP主名字","face":"//face"},
            "stat":{"view":123456,"danmaku":789,"like":1234,"coin":567,"favorite":890},
            "pages":[{"cid":11,"part":"第一集","page":1},{"cid":12,"part":"第二集","page":2}],
            "ugc_season":{"title":"合集标题文字","sections":[{"episodes":[
                {"cid":11,"id":1,"arc":{"aid":1,"bvid":"BV1","cid":11,"title":"合集视频一",
                    "pic":"//c1","duration":120,"owner":{"name":"UP主"},"stat":{"view":100,"danmaku":2}}},
                {"cid":13,"id":2,"arc":{"aid":2,"bvid":"BV2","cid":13,"title":"合集视频二",
                    "pic":"//c2","duration":121,"owner":{"name":"UP主"},"stat":{"view":200,"danmaku":3}}}
            ]}]}}"""
        val related = """"Related":[
            {"aid":7,"bvid":"BV7","title":"相关视频一","duration":65,
                "pic":"//r1","owner":{"name":"Ann"},"stat":{"view":20000,"danmaku":3}},
            {"aid":8,"bvid":"BV8","title":"相关视频二","duration":66,
                "pic":"//r2","owner":{"name":"Bob"},"stat":{"view":30000,"danmaku":4}}]"""
        val tags = """"Tags":[{"tag_id":4,"tag_name":"标签一","tag_type":"old_channel"},
            {"tag_id":5,"tag_name":"标签二","tag_type":"new_channel"}]"""
        val body = """{"code":0,"data":{$view,$related,$tags}}"""
        answer("getVideoDetail", json<BaseResponse<VideoDetailModel>>(body))
        idle(500)
        layoutScreen()
        return page to page.requireView()
    }

    private fun brightBackdrop(ambient: Float?, root: View) {
        val backdrop = activity.findViewById<ImageView>(R.id.mainBackgroundImage)
        if (ambient != null) {
            val white = IntArray(160 * 90) { Color.WHITE }
            backdrop.setImageBitmap(AmbientBackground.enlarge(white, 160, 90, ambient))
        } else {
            backdrop.setImageDrawable(null)
        }
        root.findViewById<ImageView>(R.id.image_cover)
            ?.setImageDrawable(Color.WHITE.toDrawable())
    }

    @Test
    fun videoDetailMeetsStandardAcrossThemesAndBrightCovers() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2, "classic" to 3)) {
            val (page, root) = openDetail(theme)
            val list = page.list()
            val decor = activity.window.decorView
            val levels = when (theme) {
                2 -> listOf("light" to null)
                3 -> listOf("wallpaper" to null, "std" to 0.34f, "high" to 0.5f)
                else -> listOf("std" to 0.34f, "high" to 0.5f)
            }

            for ((levelName, ambient) in levels) {
                val tag = "$name/$levelName"
                list.scrollToPosition(0)
                idle(300)
                val initialHead = list.findViewHolderForAdapterPosition(0)?.itemView
                initialHead?.findViewById<View>(R.id.button_play)?.requestFocus()
                idle(200)
                layoutScreen()
                val head = list.findViewHolderForAdapterPosition(0)?.itemView
                if (head == null) {
                    errors.add("$tag header view holder missing")
                    continue
                }
                val title = head.findViewById<TextView>(R.id.text_title)
                val subtitle = head.findViewById<TextView>(R.id.text_subtitle)
                val description = head.findViewById<TextView>(R.id.text_description)
                val nameView = head.findViewById<TextView>(R.id.text_name)
                val play = head.findViewById<TextView>(R.id.button_play)
                val uploader = head.findViewById<View>(R.id.button_uploader)
                val caption = head.findViewById<TextView>(R.id.action_caption)

                checkBody("$tag detail title", title, errors)
                checkBody("$tag detail subtitle", subtitle, errors)
                checkBody("$tag detail description", description, errors)
                checkBody("$tag uploader name", nameView, errors)
                checkBody("$tag play button", play, errors)
                brightBackdrop(ambient, root)
                checkContrast(
                    "$tag header text",
                    decor,
                    listOf("title" to title, "subtitle" to subtitle, "desc" to description),
                    errors
                )

                for ((label, pair) in listOf(
                    "play" to (play to play),
                    "uploader" to (uploader to nameView)
                )) {
                    val view = pair.first
                    view.requestFocus()
                    idle(300)
                    brightBackdrop(ambient, root)
                    layoutScreen()
                    checkContrast(
                        "$tag $label focused",
                        decor,
                        listOf(label to pair.second),
                        errors
                    )
                }
                play.requestFocus()
                idle(200)
                focusIndicator("$tag play", play, decor, null, errors)
                checkContrast(
                    "$tag title while controls focused",
                    decor,
                    listOf("title" to title, "subtitle" to subtitle),
                    errors
                )

                for ((label, icon) in listOf(
                    "like" to head.findViewById<View>(R.id.button_like),
                    "coin" to head.findViewById<View>(R.id.button_coin),
                    "favorite" to head.findViewById<View>(R.id.button_favorite)
                )) {
                    icon.requestFocus()
                    idle(300)
                    brightBackdrop(ambient, root)
                    layoutScreen()
                    if (!icon.isFocused) errors.add("$tag $label icon did not take focus")
                    if (!caption.isShown) errors.add("$tag $label focused caption not shown (U7)")
                    focusIndicator("$tag $label icon", icon, decor, null, errors)
                    checkContrast(
                        "$tag $label caption",
                        decor,
                        listOf("caption" to caption),
                        errors
                    )
                }

                val tagBox = head.findViewById<View>(R.id.view_flex_layout)
                val tagText = (tagBox as? ViewGroup)?.getChildAt(0) as? TextView
                if (tagText != null) {
                    tagText.requestFocus()
                    idle(300)
                    brightBackdrop(ambient, root)
                    checkContrast("$tag tag focused", decor, listOf("tag" to tagText), errors)
                    focusIndicator("$tag tag", tagText, decor, null, errors)
                }

                // Lane titles and cards below the header.
                for (position in 1 until (list.adapter?.itemCount ?: 0)) {
                    list.scrollToPosition(position)
                    idle(300)
                    layoutScreen()
                    val lane = list.findViewHolderForAdapterPosition(position)?.itemView ?: continue
                    val laneTitle = lane.findViewById<TextView>(R.id.top_title)
                    laneTitle?.let { checkBody("$tag lane $position title", it, errors) }
                    laneTitle?.let {
                        checkContrast(
                            "$tag lane $position title",
                            decor,
                            listOf("laneTitle" to it),
                            errors
                        )
                    }
                    val cards = lane.findViewById<RecyclerView>(R.id.recyclerView) ?: continue
                    if (cards.childCount == 0) continue
                    val first = cards.getChildAt(0) ?: continue
                    val unfocused = listOfNotNull(
                        first.findViewById<TextView>(R.id.textView)?.let { "t" to it },
                        first.findViewById<TextView>(R.id.textView_owner)?.let { "o" to it }
                    ).filter { it.second.isShown }
                    checkContrast("$tag lane $position card unfocused", decor, unfocused, errors)
                    first.requestFocus()
                    idle(500)
                    brightBackdrop(ambient, root)
                    layoutScreen()
                    val cover = first.findViewById<View>(R.id.cover)
                    if (cover != null && cover.scaleX <= 1.02f) {
                        errors.add("$tag lane $position card cover did not grow: ${cover.scaleX}")
                    }
                    cover?.let { c ->
                        clipProblem(decor, c)?.let {
                            errors.add("$tag lane $position card cover clipped: $it")
                        }
                    }
                    checkContrast("$tag lane $position card focused", decor, unfocused, errors)
                    val order = lane.findViewById<View>(R.id.button_order)
                    if (order != null && order.isShown) {
                        order.requestFocus()
                        idle(300)
                        brightBackdrop(ambient, root)
                        checkContrast(
                            "$tag reverse button focused",
                            decor,
                            listOf("order" to order.findViewById<TextView>(R.id.text_order)),
                            errors
                        )
                        focusIndicator("$tag reverse button", order, decor, null, errors)
                    }
                }
            }

            // D-pad straight-line movement across header buttons.
            list.scrollToPosition(0)
            idle(300)
            layoutScreen()
            val head = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
            val uploader = head.findViewById<View>(R.id.button_uploader)
            val play = head.findViewById<View>(R.id.button_play)
            uploader.requestFocus()
            idle(200)
            val rightToPlay = go(uploader, View.FOCUS_RIGHT, errors, "$name uploader RIGHT")
            if (rightToPlay !== play) {
                errors.add("$name uploader RIGHT did not reach play -> ${desc(rightToPlay)}")
            }
            val playToRight = go(play, View.FOCUS_RIGHT, errors, "$name play RIGHT")
            if (playToRight == null || !playToRight.isShown) {
                errors.add("$name play RIGHT lost focus -> ${desc(playToRight)}")
            }
            play.requestFocus()
            idle(200)
            val downFromPlay = go(play, View.FOCUS_DOWN, errors, "$name play DOWN")
            if (downFromPlay == null || !downFromPlay.isShown) {
                errors.add("$name play DOWN lost focus -> ${desc(downFromPlay)}")
            }
            val leftBack = go(play, View.FOCUS_LEFT, errors, "$name play LEFT")
            if (leftBack !== uploader) {
                errors.add("$name play LEFT did not reach uploader -> ${desc(leftBack)}")
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
