package com.xx.blbl.ui.settings

import com.xx.blbl.AppController
import com.xx.blbl.platform.Look

/** The switches that the player reads itself. */
object ExtraSettings {
    const val CLOCK = "clockWhilePlaying"
    const val HEAT = "showHeatBar"
    const val SKIP = "skipOpeningEnding"
    const val LOUDNESS = "loudnessBalance"

    fun enabled(key: String) =
        Look.prefs(AppController.instance()).getBoolean(key, onByDefault(key))

    internal fun onByDefault(key: String) = key != CLOCK && key != LOUDNESS
}
