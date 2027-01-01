package com.xx.blbl.ui.dialog

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
import androidx.appcompat.app.AppCompatDialog
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.model.interaction.CommentPage.Comment
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.LongPress
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

private const val BY_TIME = 0
private const val BY_LIKES = 1
private const val RETRY = "\n按确定键重新加载"

/** Comments on a video (type 1) or a post. CENTER opens replies or pictures, holding it likes. */
class CommentsPanel(context: Context, private val id: Long, private val type: Int = 1) :
    AppCompatDialog(context, R.style.DialogTheme) {
    /** The list of comments while the replies to one of them are open. */
    private class Before(
        val comments: List<Comment>,
        val title: CharSequence,
        val position: Int,
        val page: Int,
        val end: Boolean
    )

    init {
        Look.apply(getContext())
    }

    private val header = panelText(getContext(), 30, R.color.tv_on_dark)
    private val write = panelText(getContext(), 30, R.color.tv_on_dark)
    private val list = RecyclerView(getContext())
    private val rows = Rows()
    private val shown = mutableListOf<Comment>()

    /** The comment whose replies are open. */
    private var root: Comment? = null
    private var before: Before? = null
    private var order = BY_LIKES
    private var page = 0
    private var loading = false
    private var end = false
    private var total = 0

    /** What could not be sent, to try again. */
    private var draft = ""
    private var sending = false
    private val children = mutableListOf<Dialog>()
    private val liking = mutableSetOf<Long>()

    /** Only the answer to the latest request counts. */
    private var request = 0

    override fun onCreate(state: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(state)
        for (button in listOf(header, write)) {
            button.isFocusable = true
            button.setBackgroundResource(R.drawable.tv_setting_row)
            button.setPadding(Look.px(16), Look.px(16), Look.px(16), Look.px(16))
        }
        header.setOnClickListener { turnRound() }
        write.setOnClickListener { write() }
        val top = LinearLayout(context)
        top.addView(header, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val writeParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
        writeParams.leftMargin = Look.px(16)
        top.addView(write, writeParams)
        list.run {
            layoutManager = WrapContentGirdLayoutManager(context, 1)
                .apply { downAtEnd = Runnable(::load) }
            adapter = rows
            itemAnimator = null
            setPadding(0, 0, 0, Look.px(16))
            clipToPadding = false
            // An empty list would take the focus and turn grey.
            isFocusable = false
        }
        LongPress.onRows(list, ::like)
        RecyclerFocus.catchUpIn(this)
        setContentView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.tv_panel_bg)
                setPadding(Look.px(16), Look.px(8), Look.px(80), 0)
                clipToOutline = true
                addView(top, MATCH_PARENT, WRAP_CONTENT)
                addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            }
        )
        window?.run {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(Look.px(760), MATCH_PARENT)
            decorView.setPadding(0, Look.px(48), 0, Look.px(48))
            setGravity(Gravity.END)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        header.requestFocus()
        restart()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        if (root != null) closeReplies() else super.onBackPressed()
    }

    private fun turnRound() {
        if (root != null) return closeReplies()
        // Without a first page, the same order again.
        if (page > 0) order = if (order == BY_LIKES) BY_TIME else BY_LIKES
        restart()
    }

    private fun restart() {
        show(listOfNotNull(root))
        write.setText(if (root == null) R.string.write_comment else R.string.write_reply)
        page = 0
        end = false
        loading = false
        load()
    }

    private fun show(comments: List<Comment>) {
        rows.notifyItemRangeRemoved(0, shown.size)
        shown.clear()
        shown += comments
        rows.notifyItemRangeInserted(0, shown.size)
    }

    private fun showTitle(counts: CommentPage.Page?) {
        val count = counts?.let { " " + DisplayFormat.count(maxOf(it.count, it.acount).toLong()) }
            .orEmpty()
        header.text = if (root != null) {
            "‹ 回复$count"
        } else {
            "评论$count　${if (order == BY_LIKES) "最热" else "最新"} ⇄"
        }
    }

    private fun load() {
        if (loading || end) return
        loading = true
        if (page == 0) showTitle(null)
        val ticket = ++request

        fun finish(action: () -> Unit) = list.post {
            if (ticket != request || !isShowing) return@post
            loading = false
            action()
        }
        AppController.network().comments(
            type,
            id,
            root?.rpid ?: 0,
            order,
            page + 1,
            answer({ finish { sayFailure(it) } }) { response: BaseResponse<CommentPage>? ->
                val data = response?.data
                finish {
                    if (data == null) sayFailure(ApiFailure.fromResponse(response)) else add(data)
                }
            }
        )
    }

    private fun sayFailure(error: Throwable?) {
        val message = "评论加载失败：" + RequestMessages.error(context, error)
        when {
            // DOWN on the last comment tries again.
            page > 0 -> UiSupport.toast(context, message)

            else -> header.text = if (root == null) message + RETRY else message
        }
    }

    private fun add(data: CommentPage) {
        val more = data.comments()
        end = more.isEmpty()
        if (page++ == 0) {
            if (root == null) total = data.page?.count ?: 0
            showTitle(data.page)
            if (end && root == null) {
                // Bilibili sends signed-out viewers nothing in this order.
                val hidden = order == BY_TIME && !AppController.state().signedIn
                header.text = if (hidden) {
                    "登录后才能看最新评论，按确定键看最热"
                } else {
                    "还没有评论，或 UP 主关闭了评论区"
                }
            }
        } else if (end && root == null && shown.size < total && !AppController.state().signedIn) {
            // Bilibili sends signed-out viewers only the first few.
            header.append("　登录后看全部")
        }
        shown += more
        rows.notifyItemRangeInserted(shown.size - more.size, more.size)
    }

    private fun open(position: Int) {
        val comment = shown.getOrNull(position) ?: return
        val pictures = comment.pictures()
        // A comment without replies still opens, to show text the list cut short.
        if (root == null && (comment.rcount > 0 || pictures.isEmpty())) {
            before = Before(shown.toList(), header.text, position, page, end)
            root = comment
            header.requestFocus()
            restart()
        } else if (pictures.isNotEmpty()) {
            child(PictureViewer(context, pictures)).show()
        }
    }

    private fun closeReplies() {
        val before = before ?: return
        root = null
        write.setText(R.string.write_comment)
        request++
        loading = false
        page = before.page
        end = before.end
        header.text = before.title
        show(before.comments)
        RecyclerFocus.request(list, before.position)
    }

    private fun like(position: Int): Boolean {
        val comment = shown[position]
        val rpid = comment.rpid
        if (!liking.add(rpid)) return true
        val wanted = if (comment.action == 1) 0 else 1

        fun done(error: Throwable?) {
            liking.remove(rpid)
            list.post {
                if (error != null) {
                    val message = "点赞失败：" + RequestMessages.error(context, error)
                    return@post UiSupport.toast(context, message)
                }
                comment.like += wanted - comment.action
                comment.action = wanted
                val at = shown.indexOf(comment)
                if (at >= 0) rows.notifyItemChanged(at, "like")
            }
        }
        AppController.network().postForm(
            arrayOf(
                "x/v2/reply/action",
                "type",
                "$type",
                "oid",
                "$id",
                "rpid",
                "${comment.rpid}",
                "action",
                "$wanted"
            ),
            answer(::done) { response: BaseBaseResponse? ->
                done(ApiFailure.fromResponse(response))
            }
        )
        return true
    }

    override fun onStop() {
        super.onStop()
        children.forEach { it.dismiss() }
        children.clear()
    }

    private fun <T : Dialog> child(dialog: T): T = dialog.also { children += it }

    private fun write() {
        if (!AppController.state().signedIn) {
            return UiSupport.toast(context, context.getString(R.string.need_sign_in))
        }
        // The answer goes to the comment that is open now.
        val root = root
        val title = if (root == null) R.string.write_comment else R.string.write_reply
        child(
            context.askForText(context.getString(title), draft) {
                if (it.isNotEmpty()) send(it, root)
            }
        )
    }

    private fun send(text: String, to: Comment?) {
        if (sending) return
        sending = true
        draft = text

        fun done(error: Throwable?) {
            sending = false
            list.post {
                if (error != null) {
                    val message = "评论没有发出去：" + RequestMessages.error(context, error)
                    return@post UiSupport.toast(context, message)
                }
                draft = ""
                UiSupport.toast(context, "评论已发送")
                if (root != to || !isShowing) return@post
                // The latest comments start with the new one.
                if (to == null) order = BY_TIME
                restart()
            }
        }
        val place = if (to == null) emptyList() else listOf("root", to.rpid, "parent", to.rpid)
        val request = listOf("x/v2/reply/add", "type", type, "oid", id, "message", text, "plat", 1)
        AppController.network().postForm(
            (request + place).map { "$it" }.toTypedArray(),
            answer(::done) { response: BaseBaseResponse? ->
                done(ApiFailure.fromResponse(response))
            }
        )
    }

    private inner class Rows : RecyclerView.Adapter<CommentRow>() {
        override fun getItemCount() = shown.size

        override fun onCreateViewHolder(parent: ViewGroup, type: Int) = CommentRow(context).apply {
            itemView.setOnClickListener { open(bindingAdapterPosition) }
        }

        override fun onBindViewHolder(row: CommentRow, position: Int) {
            row.bind(shown[position], whole = root != null)
            if (position >= shown.size - 5) list.post(::load)
        }
    }
}
