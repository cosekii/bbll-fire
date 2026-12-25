package com.xx.blbl.ui.view.interaction

import com.xx.blbl.model.interaction.InteractionVariableModel
import kotlin.math.roundToInt

private val NUMBER = Regex("""[-+]?\d+(\.\d+)?""")

/** The conditions and assignments that the choices of an interactive video carry. */
object InteractionLogic {
    @JvmStatic
    fun find(variables: List<InteractionVariableModel>, id: String) =
        variables.find { it.id_v2 == id }

    /** Such as "$a>=2". One that cannot be read holds. */
    @JvmStatic
    fun condition(variables: List<InteractionVariableModel>, expression: String): Boolean {
        val operator = listOf(">=", "<=", "==", "<", ">").find { it in expression } ?: return true
        val right = expression.substringAfter(operator).substringBefore(operator)
        val left = find(variables, expression.substringBefore(operator))?.value
        if (left == null || !NUMBER.matches(right)) return true
        val value = right.toFloat()
        return when (operator) {
            ">=" -> left >= value
            "<=" -> left <= value
            "==" -> left == value
            "<" -> left < value
            else -> left > value
        }
    }

    /** Such as "$a=$a+1". False when it is not an assignment. */
    @JvmStatic
    fun assign(variables: List<InteractionVariableModel>, expression: String?): Boolean {
        if (expression == null || '=' !in expression) return false
        val value = evaluate(variables, expression.substringAfter('='))
        val id = expression.substringBefore('=')
        variables.filter { it.id_v2 == id }.forEach { it.value = value }
        return true
    }

    private fun evaluate(variables: List<InteractionVariableModel>, expression: String): Float {
        val operator = "+-*/".find { expression.indexOf(it) > 0 }
            ?: return if (NUMBER.matches(expression)) expression.toFloat() else 0f
        val left = find(variables, expression.substringBefore(operator))?.value
        val number = expression.substringAfter(operator).substringBefore(operator)
        if (left == null || !NUMBER.matches(number)) return 0f
        val right = number.toFloat()
        return when (operator) {
            '+' -> left + right
            '-' -> left - right
            '*' -> left * right
            else -> left / right
        }
    }

    /** Where a choice goes in a view that shows the whole picture; y counts from the bottom. */
    @JvmStatic
    fun choicePosition(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        viewportWidth: Int,
        viewportHeight: Int
    ): IntArray {
        if (viewportWidth.toDouble() / viewportHeight >= width.toDouble() / height) {
            val scale = viewportHeight.toDouble() / height
            return intArrayOf(
                ((viewportWidth - width * scale) / 2 + x * scale).roundToInt(),
                ((height - y) * scale).toInt()
            )
        }
        val scale = viewportWidth.toDouble() / width
        return intArrayOf(
            (x * scale).roundToInt(),
            ((viewportHeight - height * scale) / 2 + (height - y) * scale).toInt()
        )
    }
}
