package com.xx.blbl.ui.view.interaction

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatTextView
import com.xx.blbl.R
import com.xx.blbl.model.interaction.InteractionEdgeQuestionChoiceModel
import com.xx.blbl.model.interaction.InteractionEdgeQuestionModel
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.model.interaction.InteractionStoryModel
import com.xx.blbl.model.interaction.InteractionVariableModel
import com.xx.blbl.platform.Look

/** The choices of an interactive video, over its picture. */
class InteractionVideoHandleView(context: Context, attributes: AttributeSet? = null) :
    FrameLayout(context, attributes) {
    interface Callback {
        fun onPauseVideo()

        /** Only for a choice that leads to another part. */
        fun onChoice(choice: InteractionEdgeQuestionChoiceModel)
    }

    var callback: Callback? = null
    var currentCid = 0L
    private var askedCid = 0L
    private var model: InteractionModel? = null
    private val variables = mutableListOf<InteractionVariableModel>()
    private var viewportWidth = 0
    private var viewportHeight = 0
    private val score = AppCompatTextView(context).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(Look.px(20), Look.px(20), Look.px(20), Look.px(20))
        }
        setPadding(Look.px(20), Look.px(20), Look.px(20), Look.px(20))
        setBackgroundResource(R.drawable.transparent_black_bg)
        setTypeface(null, Typeface.BOLD)
    }

    fun setVideoViewport(width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
    }

    fun setModel(model: InteractionModel) {
        this.model = model
        for (variable in model.hidden_vars ?: return) {
            if (variables.none { it.id_v2 == variable.id_v2 }) variables += variable
        }
        showScore()
    }

    /** Asks once the video has reached the question. */
    fun askAt(position: Long) = ask { it.cid == currentCid && position >= it.start_pos }

    /** Asks at the end of the video, wherever the question was. */
    fun askAtEnd() = ask { true }

    private fun ask(reached: (InteractionStoryModel) -> Boolean) {
        val questions = model?.edges?.questions
        if (questions.isNullOrEmpty()) return
        for (story in model?.story_list.orEmpty()) {
            if (story.cid == askedCid || !reached(story)) continue
            show(questions)
            askedCid = story.cid
        }
    }

    private fun show(questions: List<InteractionEdgeQuestionModel>) {
        removeAllViews()
        for (question in questions) {
            if (question.pause_video == 1) callback?.onPauseVideo()
            val choices = question.choices?.filter {
                InteractionLogic.condition(variables, it.condition.orEmpty())
            } ?: continue
            if (question.type == 2) showOnPicture(choices) else showInRow(choices)
        }
        showScore()
    }

    private fun showOnPicture(choices: List<InteractionEdgeQuestionChoiceModel>) {
        val size = model?.edges?.dimension
        for (choice in choices) {
            val (left, top) = if (size == null) {
                intArrayOf(choice.x, choice.y)
            } else {
                InteractionLogic.choicePosition(
                    choice.x,
                    choice.y,
                    size.width,
                    size.height,
                    if (viewportWidth > 0) viewportWidth else width,
                    if (viewportHeight > 0) viewportHeight else height
                )
            }
            val place = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            place.setMargins(left, top, 0, 0)
            addView(button(choice), place)
        }
        post { getChildAt(0)?.requestFocus() }
    }

    private fun showInRow(choices: List<InteractionEdgeQuestionChoiceModel>) {
        val row = LinearLayout(context)
        row.setPadding(Look.px(20), Look.px(10), Look.px(20), Look.px(30))
        addView(
            row,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )
        for (choice in choices) {
            val place = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            place.gravity = Gravity.CENTER
            place.marginStart = Look.px(5)
            place.marginEnd = Look.px(5)
            row.addView(button(choice), place)
        }
        row.post { row.getChildAt(0)?.requestFocus() }
    }

    private fun button(choice: InteractionEdgeQuestionChoiceModel) =
        AppCompatButton(context).apply {
            text = choice.option
            setBackgroundResource(R.drawable.button_common)
            setTextColor(AppCompatResources.getColorStateList(context, R.color.tv_text))
            setOnClickListener { choose(choice) }
        }

    private fun choose(choice: InteractionEdgeQuestionChoiceModel) {
        if (choice.cid != 0L) callback?.onChoice(choice)
        removeAllViews()
        choice.native_action?.split(";")?.forEach { InteractionLogic.assign(variables, it) }
    }

    private fun showScore() {
        val shown = variables.count { it.is_show == 1 }
        val text = StringBuilder()
        variables.forEachIndexed { index, variable ->
            if (variable.is_show != 1) return@forEachIndexed
            text.append(variable.name).append('：').append(variable.value)
            if (index != shown - 1) text.append('\n')
        }
        if (score.parent == null && text.isNotEmpty()) addView(score)
        score.text = text
    }
}
