package com.xx.blbl.ui.view.interaction

import com.xx.blbl.model.interaction.InteractionVariableModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InteractionLogicTest {
    private fun variable(id: String, value: Float) = InteractionVariableModel().also {
        it.id_v2 = id
        it.value = value
    }

    private val variables = listOf(variable("score", 10f), variable("lives", 3f))

    @Test
    fun checksConditions() {
        val conditions = mapOf(
            "score>=10" to true,
            "score>10" to false,
            "score<=10" to true,
            "score<10" to false,
            "score==10" to true,
            "score==9" to false,
            "score>-1.5" to true,
            "score>=+10.0" to true
        )
        for ((condition, holds) in conditions) {
            assertEquals(condition, holds, InteractionLogic.condition(variables, condition))
        }
        for (unreadable in listOf("unknown>999", "score>invalid", "", "score==10==20")) {
            assertEquals(unreadable, true, InteractionLogic.condition(variables, unreadable))
        }
    }

    @Test
    fun assignsOneAfterAnother() {
        val steps = listOf(
            "score=score+2.5" to 12.5f,
            "score=score-1.5" to 11f,
            "score=lives*4" to 12f,
            "score=score/3" to 4f,
            "score=-2.5" to -2.5f,
            "score=unknown+7" to 0f,
            "score=+2" to 2f,
            "score=not-a-number" to 0f,
            "score=lives/0" to Float.POSITIVE_INFINITY
        )
        for ((step, value) in steps) {
            assertEquals(step, true, InteractionLogic.assign(variables, step))
            assertEquals(step, value, InteractionLogic.find(variables, "score")?.value)
        }
        for (other in listOf("missing equals", "", null)) {
            assertEquals(false, InteractionLogic.assign(variables, other))
        }
        assertEquals(3f, InteractionLogic.find(variables, "lives")?.value)
        assertNull(InteractionLogic.find(variables, "absent"))
    }

    @Test
    fun placesAChoiceInAViewOfAnyShape() {
        fun place(width: Int, height: Int) =
            InteractionLogic.choicePosition(640, 360, 1920, 1080, width, height).toList()
        assertEquals(listOf(640, 720), place(1920, 1080))
        assertEquals("bars at the sides", listOf(960, 720), place(2560, 1080))
        assertEquals("bars above and below", listOf(640, 900), place(1920, 1440))
        val rounded = InteractionLogic.choicePosition(1, 1, 3, 3, 2, 2).toList()
        assertEquals(listOf(1, 1), rounded)
    }
}
