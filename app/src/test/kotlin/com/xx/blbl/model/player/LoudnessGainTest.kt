package com.xx.blbl.model.player

import com.google.gson.Gson
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Boundaries of the loudness gain and how Gson fills [VolumeInfo] from playurl JSON. */
class LoudnessGainTest {
    private fun volume(measured: Double?, target: Double?) = VolumeInfo().apply {
        measured_i = measured
        target_i = target
    }

    @Test
    fun missingOrIncompleteDataKeepsFullVolume() {
        assertEquals(1f, loudnessGain(null), 0f)
        assertEquals(1f, loudnessGain(VolumeInfo()), 0f)
        assertEquals(1f, loudnessGain(volume(null, -14.0)), 0f)
        assertEquals(1f, loudnessGain(volume(-10.0, null)), 0f)
    }

    @Test
    fun notFiniteNumbersKeepFullVolume() {
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertEquals(1f, loudnessGain(volume(bad, -14.0)), 0f)
            assertEquals(1f, loudnessGain(volume(-10.0, bad)), 0f)
        }
    }

    @Test
    fun implausibleLoudnessKeepsFullVolume() {
        for (bad in listOf(-70.1, -100.0, -1e9, 0.0, 1.0, 20.0)) {
            assertEquals("measured $bad", 1f, loudnessGain(volume(bad, -14.0)), 0f)
            assertEquals("target $bad", 1f, loudnessGain(volume(-10.0, bad)), 0f)
        }
    }

    @Test
    fun neverAmplifiesOnlyAttenuates() {
        assertEquals(1f, loudnessGain(volume(-14.0, -14.0)), 0f)
        assertEquals(1f, loudnessGain(volume(-20.0, -14.0)), 0f)
        assertEquals(1f, loudnessGain(volume(-70.0, -14.0)), 0f)
        assertEquals(0.1f, loudnessGain(volume(-6.0, -26.0)), 1e-6f)
        assertEquals(0.001f, loudnessGain(volume(-10.0, -70.0)), 1e-7f)
        val fractional = loudnessGain(volume(-10.2, -14.0))
        assertEquals(10.0.pow(-3.8 / 20.0).toFloat(), fractional, 1e-6f)
    }

    @Test
    fun readsTopLevelVolumeObjectWithIntegerOrDecimalNumbers() {
        val text = """{"quality":80,"volume":{"measured_i":-9.5,"measured_lra":4.2,
            "measured_tp":1.25,"measured_threshold":-19.5,"target_offset":-0.5,
            "target_i":-14,"target_tp":-1}}"""
        val info = Gson().fromJson(text, PlayInfoModel::class.java)
        val volume = info.volume
        assertEquals(-9.5, volume?.measured_i ?: 0.0, 0.0)
        assertEquals(4.2, volume?.measured_lra ?: 0.0, 0.0)
        assertEquals(1.25, volume?.measured_tp ?: 0.0, 0.0)
        assertEquals(-19.5, volume?.measured_threshold ?: 0.0, 0.0)
        assertEquals(-0.5, volume?.target_offset ?: 0.0, 0.0)
        assertEquals(-14.0, volume?.target_i ?: 0.0, 0.0)
        assertEquals(-1.0, volume?.target_tp ?: 0.0, 0.0)
        assertEquals(10.0.pow(-4.5 / 20.0).toFloat(), loudnessGain(volume), 1e-6f)
    }

    @Test
    fun ignoresVolumeInsideDashAndHandlesNullOrPartialVolume() {
        val inDash = """{"dash":{"volume":{"measured_i":-8,"target_i":-16}}}"""
        assertNull(Gson().fromJson(inDash, PlayInfoModel::class.java).volume)
        val missing = Gson().fromJson("""{"quality":80}""", PlayInfoModel::class.java)
        assertNull(missing.volume)
        assertEquals(1f, loudnessGain(missing.volume), 0f)
        val nullVolume = Gson().fromJson("""{"volume":null}""", PlayInfoModel::class.java)
        assertNull(nullVolume.volume)
        assertEquals(1f, loudnessGain(nullVolume.volume), 0f)
        val partial = Gson().fromJson("""{"volume":{"measured_i":-8}}""", PlayInfoModel::class.java)
        assertEquals(1f, loudnessGain(partial.volume), 0f)
        val nullField = Gson().fromJson(
            """{"volume":{"measured_i":null,"target_i":-14}}""",
            PlayInfoModel::class.java
        )
        assertEquals(1f, loudnessGain(nullField.volume), 0f)
    }
}
