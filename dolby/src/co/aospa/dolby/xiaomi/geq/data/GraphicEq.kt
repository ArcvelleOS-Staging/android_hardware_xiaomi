/*
 * SPDX-License-Identifier: Apache-2.0
 */
package co.aospa.dolby.xiaomi.geq.data

import kotlin.math.ln
import kotlin.math.roundToInt

internal object GraphicEq {
    const val PREFIX = "GraphicEQ:"
    private val whitespace = Regex("\\s+")

    fun parse(text: String): List<BandGain> {
        require(text.startsWith(PREFIX, ignoreCase = true))
        val points = text.substring(PREFIX.length).trim().removeSuffix(";").split(';').map {
            val fields = it.trim().split(whitespace)
            require(fields.size == 2) { "Expected a frequency and a gain" }
            val hz = fields[0].toInt()
            val db = fields[1].toDouble()
            require(hz > 0 && db.isFinite() && db in -120.0..120.0)
            hz to db * 10
        }
        return resample(points, EqualizerCurve.nativeFrequencies)
    }

    // Input gains and the editor's output gains are both in tenths of a dB.
    fun resample(points: List<Pair<Int, Double>>, frequencies: List<Int>): List<BandGain> {
        require(points.isNotEmpty() && points.zipWithNext().all { (a, b) -> a.first < b.first })
        return frequencies.map { hz ->
            val match = points.binarySearchBy(hz) { it.first }
            val gain = if (match >= 0) points[match].second else {
                val next = -match - 1
                when (next) {
                    0 -> points.first().second
                    points.size -> points.last().second
                    else -> {
                        val (lo, a) = points[next - 1]
                        val (hi, b) = points[next]
                        a + (b - a) * ln(hz.toDouble() / lo) / ln(hi.toDouble() / lo)
                    }
                }
            }
            BandGain(hz, gain.roundToInt().coerceIn(-100, 100))
        }
    }
}
