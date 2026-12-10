/*
 * SPDX-License-Identifier: Apache-2.0
 */
package co.aospa.dolby.xiaomi.geq.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Gains use tenths of a dB. Bells use distance in octaves on the native GEQ grid. */
internal enum class ToneAdjustment {
    KICK, LOW_MID_CUT, VOICE, TREBLE_LIFT, SOFT_HIGHS, HEADROOM;

    fun apply(bands: List<BandGain>): List<BandGain> {
        require(EqualizerCurve.isEditable(bands))
        val native = EqualizerCurve.toNative(bands)
        val peak = native.maxOf { it.gain }.coerceAtLeast(0)
        return native.map { band ->
            val delta = when (this) {
                KICK -> bell(band.band, 95, 1.0, 18)
                LOW_MID_CUT -> bell(band.band, 320, 0.8, -15)
                VOICE -> bell(band.band, 2200, 0.9, 15)
                TREBLE_LIFT -> {
                    // Ramp the GEQ in log-frequency space from 3 to 9 kHz.
                    val position = ln(band.band.toDouble() / 3000) / ln(3.0)
                    (15 * position.coerceIn(0.0, 1.0)).roundToInt()
                }
                SOFT_HIGHS -> bell(band.band, 6900, 0.85, -15)
                HEADROOM -> -peak
            }
            band.copy(gain = (band.gain + delta).coerceIn(-100, 100))
        }
    }

    private fun bell(hz: Int, center: Int, width: Double, gain: Int): Int {
        val distance = ln(hz.toDouble() / center) / (ln(2.0) * width)
        return (gain * exp(-0.5 * distance * distance)).roundToInt()
    }
}
