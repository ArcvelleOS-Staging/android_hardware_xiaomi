/*
 * SPDX-License-Identifier: Apache-2.0
 */
package co.aospa.dolby.xiaomi.geq.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Gains use tenths of a dB. Bells use distance in octaves on the native GEQ grid. */
internal enum class ToneAdjustment {
    KICK, VOICE, SOFT_HIGHS, HEADROOM;

    fun apply(bands: List<BandGain>): List<BandGain> {
        require(EqualizerCurve.isEditable(bands))
        val native = EqualizerCurve.toNative(bands)
        val peak = native.maxOf { it.gain }.coerceAtLeast(0)
        return native.map { band ->
            val delta = when (this) {
                KICK -> bell(band.band, 95, 1.0, 18)
                VOICE -> bell(band.band, 2200, 0.9, 15)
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
