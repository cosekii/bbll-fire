package com.xx.blbl.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckTest {
    @Test
    fun comparesVersionsByNumber() {
        val installed = mapOf(
            "v0.3.10" to "0.3.9 (12)",
            "v0.4" to "0.3.9 (12)",
            "v1.0.0" to "0.9.9 (30)"
        )
        for ((tag, current) in installed) assertEquals(tag, true, UpdateCheck.newer(tag, current))
        for (current in listOf("0.3.4 (7)", "0.3.5 (8)", "0.4.0 (13)")) {
            assertEquals(current, false, UpdateCheck.newer("v0.3.4", current))
        }
        assertEquals(false, UpdateCheck.newer("v0.4", "0.4.0 (13)"))
    }
}
