package com.xx.blbl.ui.view.interaction

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.xx.blbl.R
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.playback.AppTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The choices of an interactive video. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class InteractionViewTest : AppTest() {
    private val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
    private lateinit var view: InteractionVideoHandleView
    private val log = mutableListOf<String>()

    @Before
    fun openView() {
        controller.get().setTheme(R.style.Theme_Blbl_NoActionBar)
        controller.setup()
        view = InteractionVideoHandleView(controller.get())
        controller.get().setContentView(view)
        view.callback = object : InteractionVideoHandleView.Callback {
            override fun onPauseVideo() {
                log += "pause"
            }

            override fun onChoice(
                choice: com.xx.blbl.model.interaction.InteractionEdgeQuestionChoiceModel
            ) {
                log += "cid ${choice.cid}"
            }
        }
        view.currentCid = 11
        idle()
    }

    @After
    fun closeView() {
        controller.destroy()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun choice(cid: Int, option: String, more: String = "") =
        """{"cid":$cid,"option":"$option"$more}"""

    private fun show(
        choices: List<String>,
        question: String = "",
        cid: Int = 11,
        edge: String = "",
        variables: String = ""
    ) = view.setModel(
        json<InteractionModel>(
            """{"story_list":[{"cid":$cid,"start_pos":5000}],"hidden_vars":[$variables],
            "edges":{"questions":[{"choices":$choices$question}]$edge}}"""
        )
    )

    private fun all(parent: ViewGroup = view): List<View> =
        (0 until parent.childCount).map(parent::getChildAt)
            .flatMap { listOf(it) + if (it is ViewGroup) all(it) else emptyList() }

    private fun options() = all().filterIsInstance<Button>()

    private fun score() =
        all().filterIsInstance<TextView>().filter { it !is Button }.map { it.text.toString() }

    @Test
    fun asksWhenTheVideoGetsThere() {
        show(listOf(choice(21, "left"), choice(22, "right")), ""","pause_video":1""")
        view.askAt(4999)
        assertEquals(0, view.childCount)
        view.askAt(5000)
        idle()
        assertEquals(listOf("left", "right"), options().map { it.text.toString() })
        assertTrue(options()[0].isFocused)
        assertEquals(listOf("pause"), log)
        view.askAt(6000)
        assertEquals(listOf("pause"), log)
        options()[1].performClick()
        assertEquals(listOf("pause", "cid 22"), log)
        assertEquals(0, view.childCount)
    }

    @Test
    fun asksAtTheEndWhateverThePosition() {
        show(listOf(choice(21, "left")), cid = 99)
        view.askAt(9000)
        assertEquals(0, view.childCount)
        view.askAtEnd()
        assertEquals(1, options().size)
        options()[0].performClick()
        view.askAtEnd()
        assertEquals(0, view.childCount)
    }

    @Test
    fun placesTheChoicesOnThePicture() {
        view.setVideoViewport(1920, 1080)
        show(
            listOf(choice(21, "a", ""","x":100,"y":440"""), choice(22, "b", ""","x":0,"y":0""")),
            ""","type":2""",
            edge = ""","dimension":{"width":960,"height":540}"""
        )
        view.askAt(5000)
        idle()
        val places = options().map {
            (it.layoutParams as ViewGroup.MarginLayoutParams).let { at ->
                at.leftMargin to at.topMargin
            }
        }
        assertEquals(listOf(200 to 200, 0 to 1080), places)
        assertTrue(options()[0].isFocused)
    }

    @Test
    fun choicesDependOnWhatWasChosenBefore() {
        val rich = choice(21, "rich", ""","condition":"${'$'}a>=2"""")
        val variables = """{"id_v2":"${'$'}a","name":"coins","value":1,"is_show":1},
            {"id_v2":"${'$'}b","name":"secret","value":3,"is_show":0}"""
        val earn = choice(0, "earn", ""","native_action":"${'$'}a=${'$'}a+1;${'$'}b=0"""")
        show(listOf(rich, earn), variables = variables)
        view.askAt(5000)
        assertEquals(listOf("earn"), options().map { it.text.toString() })
        assertEquals(listOf("coins：1.0"), score())
        options()[0].performClick()
        assertEquals(emptyList<String>(), log)
        view.currentCid = 12
        show(listOf(rich, earn), cid = 12, variables = variables)
        view.askAt(5000)
        assertEquals(listOf("rich", "earn"), options().map { it.text.toString() })
        assertEquals(listOf("coins：2.0"), score())
    }

    @Test
    fun aVideoWithoutQuestionsAsksNothing() {
        view.askAt(5000)
        view.askAtEnd()
        view.setModel(json("""{"edges":{},"story_list":[{"cid":11}]}"""))
        view.askAt(5000)
        view.askAtEnd()
        view.setModel(
            json("""{"edges":{"questions":[{}]},"story_list":[{"cid":11}]}""")
        )
        view.askAt(5000)
        assertEquals(0, view.childCount)
    }
}
