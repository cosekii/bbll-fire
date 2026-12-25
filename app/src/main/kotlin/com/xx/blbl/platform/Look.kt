package com.xx.blbl.platform

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.core.content.edit
import com.xx.blbl.R
import kotlin.math.roundToInt

private val ACCENTS =
    listOf(0, R.style.LookAccentPink, R.style.LookAccentBlue, R.style.LookAccentPurple)
private val RADII = listOf(18, 8, 30)

/** Appearance choices, all from 外观设置. Applied over whichever theme is active. */
object Look {
    const val BACKGROUND = "look_background"
    const val FONT = "look_font"
    const val FOCUS = "look_focus"
    const val ACCENT = "look_accent"
    const val RADIUS = "look_radius"
    const val REDUCE_MOTION = "look_reduce_motion"

    const val SHADOW = 0
    const val OUTLINE = 2
    const val NO_ARTWORK = 3

    // Set by apply(); read by every cover on screen.
    @JvmField var background = 0

    @JvmField var focus = 0

    @JvmField var radius = RADII[0]

    @JvmField var reduceMotion = false

    private var scale = 1f

    /** A length of the 1920-wide design on this screen, by the same table as the px dimens. */
    @JvmStatic
    fun px(length: Int) = (length * scale).roundToInt()

    @JvmStatic
    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("BLBL", 0)

    /** A dialog has its own theme, so it needs this call as well as the activity. */
    @JvmStatic
    fun apply(context: Context) {
        val prefs = prefs(context)
        // Sticks with 1 GB start without the blurred background; 外观设置 can turn it on.
        if (BACKGROUND !in prefs && memory(context) < 1300L shl 20) {
            prefs.edit { putInt(BACKGROUND, NO_ARTWORK) }
        }
        background = prefs.getInt(BACKGROUND, 0)
        focus = prefs.getInt(FOCUS, SHADOW)
        scale = context.resources.getDimension(R.dimen.px1000) / 1000
        radius = px(prefs.choice(RADIUS, RADII))
        reduceMotion = prefs.getInt(REDUCE_MOTION, 0) != 0
        TvMotion.systemScale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        val accent = prefs.choice(ACCENT, ACCENTS)
        if (accent != 0) context.theme.applyStyle(accent, true)
        if (prefs.getInt(FONT, 0) != 0) context.theme.applyStyle(R.style.LookSystemFont, true)
    }

    private fun memory(context: Context): Long {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem
    }

    private fun SharedPreferences.choice(key: String, values: List<Int>) =
        values[getInt(key, 0).coerceIn(values.indices)]
}
