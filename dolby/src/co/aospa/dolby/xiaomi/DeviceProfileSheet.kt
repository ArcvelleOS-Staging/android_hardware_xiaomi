// SPDX-License-Identifier: Apache-2.0

package co.aospa.dolby.xiaomi

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceProfileSheet(
    controller: DolbyController,
    expandCurrent: Boolean,
    onDismiss: () -> Unit,
) {
    val assignments by controller.deviceProfiles.assignments.collectAsState()
    val home by controller.homeProfile.collectAsState()
    val names = stringArrayResource(R.array.dolby_profile_entries)
    val ids = stringArrayResource(R.array.dolby_profile_values).map { it.toInt() }
    val homeLabel = names.getOrNull(ids.indexOf(home))?.let {
        stringResource(R.string.dolby_device_home_value, it)
    } ?: stringResource(R.string.dolby_device_follow_home)
    val current = assignments.firstOrNull { it.current }
    val saved = assignments.filterNot { it.current }
    var expandedKey by rememberSaveable {
        mutableStateOf(if (expandCurrent) current?.output?.key else null)
    }

    @Composable
    fun OutputRow(row: OutputAssignment) {
        val output = row.output
        val sameName = assignments.count { it.output.name == output.name } > 1
        val title = if (sameName && output.key.startsWith("bt/")) {
            stringResource(R.string.dolby_device_named_address, output.name, output.key.takeLast(5))
        } else output.name
        val expanded = expandedKey == output.key
        val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "Output disclosure")
        val rowState = stringResource(
            if (expanded) R.string.dolby_device_expanded else R.string.dolby_device_collapsed
        )
        Column {
            Surface(
                onClick = { expandedKey = if (expanded) null else output.key },
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = rowState },
                shape = if (expanded) RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp)
                    else RoundedCornerShape(24.dp),
                color = if (row.current) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(names.getOrNull(ids.indexOf(row.profile)) ?: homeLabel,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_expand_more_24),
                        contentDescription = null,
                        modifier = Modifier.rotate(angle),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (expanded) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 3.dp)
                        .clip(RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .selectableGroup(),
                ) {
                    (listOf<Int?>(null) + ids).forEach { id ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(
                                selected = row.profile == id, role = Role.RadioButton,
                                onClick = {
                                    controller.assignOutputProfile(output, id)
                                    expandedKey = null
                                },
                            ).padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = row.profile == id, onClick = null)
                            Text(if (id == null) homeLabel else names[ids.indexOf(id)])
                        }
                    }
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(stringResource(R.string.dolby_device_profiles), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.dolby_device_profiles_summary),
                    modifier = Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            }
            item { Text(stringResource(R.string.dolby_device_current_section), style = MaterialTheme.typography.labelLarge) }
            if (current == null) {
                item { Text(stringResource(R.string.dolby_device_profiles_empty)) }
            } else {
                item(key = current.output.key) { OutputRow(current) }
            }
            if (saved.isNotEmpty()) {
                item { Text(stringResource(R.string.dolby_device_saved_section), style = MaterialTheme.typography.labelLarge) }
                items(saved, key = { it.output.key }) { OutputRow(it) }
            }
        }
    }
}
