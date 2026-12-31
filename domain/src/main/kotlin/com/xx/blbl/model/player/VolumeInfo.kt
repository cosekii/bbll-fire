package com.xx.blbl.model.player

import java.io.Serializable
import kotlin.math.pow

/** Loudness of a video's sound from playurl (`voice_balance=1`), in LUFS. */
class VolumeInfo : Serializable {
    var measured_i: Double? = null
    var measured_lra: Double? = null
    var measured_tp: Double? = null
    var measured_threshold: Double? = null
    var target_offset: Double? = null
    var target_i: Double? = null
    var target_tp: Double? = null
}

/**
 * Player volume in 0..1 that brings measured loudness down to target loudness. Only attenuates;
 * missing or implausible LUFS (outside the -70 LUFS absolute gate to 0 LUFS full scale) keeps 1.
 */
fun loudnessGain(volume: VolumeInfo?): Float {
    val measured = volume?.measured_i ?: return 1f
    val target = volume.target_i ?: return 1f
    if (!measured.isFinite() || !target.isFinite()) return 1f
    if (measured < MIN_LUFS || measured >= 0.0 || target < MIN_LUFS || target >= 0.0) return 1f
    val deltaDb = target - measured
    if (deltaDb >= 0.0) return 1f
    return 10.0.pow(deltaDb / 20.0).toFloat()
}

private const val MIN_LUFS = -70.0
