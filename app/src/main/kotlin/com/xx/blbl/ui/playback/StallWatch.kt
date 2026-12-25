package com.xx.blbl.ui.playback

/** Tells that a player which says it is playing has not moved for 10 seconds. */
class StallWatch {
    private var last = -1L
    private var still = 0

    /** Called on every tick of the player page. */
    fun stuck(position: Long): Boolean {
        still = if (position == last) still + 1 else 0
        last = position
        return still >= TICKS_IN_10_S
    }

    fun reset() {
        last = -1
        still = 0
    }

    private companion object {
        const val TICKS_IN_10_S = 20
    }
}
