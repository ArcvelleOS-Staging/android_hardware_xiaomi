/*
 * SPDX-License-Identifier: Apache-2.0
 */
package co.aospa.dolby.xiaomi.geq.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import co.aospa.dolby.xiaomi.R
import co.aospa.dolby.xiaomi.geq.data.BandGain
import co.aospa.dolby.xiaomi.geq.data.EqualizerCurve
import co.aospa.dolby.xiaomi.geq.data.ToneAdjustment

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToneSheet(
    bands: List<BandGain>,
    onDismiss: () -> Unit,
    onApply: (ToneAdjustment) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var selected by remember(bands) { mutableStateOf<ToneAdjustment?>(null) }
    val choices = remember(bands) {
        val current = EqualizerCurve.toNative(bands)
        ToneAdjustment.values().filter { it.apply(bands) != current }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(stringResource(R.string.dolby_eq_tone_tools), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.dolby_eq_tone_hint),
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ToneAdjustment.values().forEachIndexed { index, tool ->
                    val (title, hint) = when (tool) {
                        ToneAdjustment.KICK -> R.string.dolby_eq_kick to R.string.tone_kick_hint
                        ToneAdjustment.LOW_MID_CUT -> R.string.dolby_eq_low_mid_cut to R.string.tone_mid_hint
                        ToneAdjustment.VOICE -> R.string.dolby_eq_voice to R.string.tone_voice_hint
                        ToneAdjustment.TREBLE_LIFT -> R.string.dolby_eq_treble_lift to R.string.tone_treble_hint
                        ToneAdjustment.SOFT_HIGHS -> R.string.dolby_eq_soft_highs to R.string.tone_high_hint
                        ToneAdjustment.HEADROOM -> R.string.dolby_eq_headroom to R.string.tone_peak_hint
                    }
                    val active = selected == tool
                    val enabled = tool in choices
                    val top = if (index == 0) 24.dp else 4.dp
                    val bottom = if (index == ToneAdjustment.values().lastIndex) 24.dp else 4.dp
                    val ink = if (active) colors.onPrimaryContainer else colors.onSurface
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom))
                            .background(if (active) colors.primaryContainer else colors.surfaceContainerHigh)
                            .selectable(active, enabled = enabled, role = Role.RadioButton) { selected = tool }
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(title), style = MaterialTheme.typography.titleMedium,
                                color = if (enabled) ink else ink.copy(alpha = 0.48f))
                            Text(stringResource(if (enabled) hint else R.string.tone_no_change),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (active) ink else colors.onSurfaceVariant)
                        }
                        RadioButton(selected = active, onClick = null, enabled = enabled)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            Button(enabled = selected != null, onClick = { selected?.let(onApply) }) {
                Text(stringResource(R.string.tone_apply))
            }
        }
    }
}
