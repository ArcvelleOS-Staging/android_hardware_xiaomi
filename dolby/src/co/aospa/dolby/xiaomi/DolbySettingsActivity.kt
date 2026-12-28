/*
 * Copyright (C) 2023-26 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.xiaomi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import co.aospa.dolby.xiaomi.geq.ui.EqualizerViewModel
import com.android.settingslib.spa.framework.theme.SettingsTheme

class DolbySettingsActivity : ComponentActivity() {

    private val dolbyController by lazy { DolbyController.getInstance(this) }
    private val equalizerViewModel: EqualizerViewModel by viewModels { EqualizerViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DolbyTheme {
                DolbyComposeScreen(
                    context = this,
                    controller = dolbyController,
                    equalizerViewModel = equalizerViewModel,
                    onResetAll = { dolbyController.resetAllProfiles() },
                )
            }
        }
    }
}

// Some black overlays map both the page and Material containers to black.
// Keep the canvas black and restore the elevation steps with the user's palette.
private fun ColorScheme.dolbySurfaces(): ColorScheme {
    if (background != Color.Black || surfaceContainer != background) return this
    val tone = lerp(onSurface, primary, 0.32f)
    fun layer(amount: Float) = tone.copy(alpha = amount).compositeOver(background)
    return copy(
        surfaceContainerLowest = layer(0.04f),
        surfaceContainerLow = layer(0.085f),
        surfaceContainer = layer(0.135f),
        surfaceContainerHigh = layer(0.17f),
        surfaceContainerHighest = layer(0.21f),
    )
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun DolbyTheme(content: @Composable () -> Unit) {
    SettingsTheme {
        val scheme = MaterialTheme.colorScheme
        MaterialExpressiveTheme(
            colorScheme = remember(scheme) { scheme.dolbySurfaces() },
            typography = MaterialTheme.typography,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
