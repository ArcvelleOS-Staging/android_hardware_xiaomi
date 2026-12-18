/*
 * Copyright (C) 2026 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.xiaomi

import android.os.SystemClock
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Use the themed Material track and handle, keeping the existing audio haptics. */
@Composable
internal fun DolbySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val view = LocalView.current
    var lastTickTime by remember { mutableLongStateOf(0L) }
    val tickCount = if (steps > 0) steps + 1 else 20
    fun tickPosition(position: Float): Int =
        (((position - valueRange.start) /
            (valueRange.endInclusive - valueRange.start)) * tickCount).roundToInt()
    Slider(
        value = value,
        onValueChange = { nextValue ->
            val now = SystemClock.uptimeMillis()
            if (tickPosition(nextValue) != tickPosition(value) && now - lastTickTime >= 40L) {
                view.performDolbySliderTickHaptic()
                lastTickTime = now
            }
            onValueChange(nextValue)
        },
        modifier = modifier.heightIn(min = 48.dp),
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        onValueChangeFinished = {
            view.performDolbySliderReleaseHaptic()
            onValueChangeFinished?.invoke()
        },
    )
}
