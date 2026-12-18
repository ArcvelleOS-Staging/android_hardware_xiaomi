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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import co.aospa.dolby.xiaomi.geq.ui.EqualizerViewModel
import com.android.settingslib.spa.framework.theme.SettingsTheme

class DolbySettingsActivity : ComponentActivity() {

    private val dolbyController by lazy { DolbyController.getInstance(this) }
    private val equalizerViewModel: EqualizerViewModel by viewModels { EqualizerViewModel.Factory }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SettingsTheme {
                // Retain the system Settings palette and typography.
                MaterialExpressiveTheme(
                    colorScheme = MaterialTheme.colorScheme,
                    typography = MaterialTheme.typography,
                    motionScheme = MotionScheme.expressive(),
                ) {
                    DolbyComposeScreen(
                        context = this,
                        controller = dolbyController,
                        equalizerViewModel = equalizerViewModel,
                        onResetAll = {
                            dolbyController.resetAllProfiles()
                        },
                    )
                }
            }
        }
    }
}
