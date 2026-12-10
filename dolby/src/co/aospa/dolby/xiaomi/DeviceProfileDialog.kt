// SPDX-License-Identifier: Apache-2.0

package co.aospa.dolby.xiaomi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun DeviceProfileDialog(controller: DolbyController, onDismiss: () -> Unit) {
    val assignments by controller.deviceProfiles.assignments.collectAsState()
    val names = stringArrayResource(R.array.dolby_profile_entries)
    val ids = stringArrayResource(R.array.dolby_profile_values).map { it.toInt() }
    val followHome = stringResource(R.string.dolby_device_follow_home)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dolby_device_profiles)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.dolby_device_profiles_summary))
                if (assignments.none { it.current }) {
                    Text(stringResource(R.string.dolby_device_profiles_empty))
                }
                assignments.forEach { row ->
                    key(row.output.key) {
                        var expanded by remember { mutableStateOf(false) }
                        val output = row.output
                        val sameName = assignments.count { it.output.name == output.name } > 1
                        val name = if (sameName && output.key.startsWith("bt/")) {
                            stringResource(R.string.dolby_device_named_address, output.name, output.key.takeLast(5))
                        } else output.name
                        val label = if (row.current) stringResource(R.string.dolby_device_current, name) else name
                        Text(label, style = MaterialTheme.typography.titleSmall)
                        Box {
                            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(row.profile?.let { names.getOrNull(ids.indexOf(it)) } ?: followHome)
                            }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                DropdownMenuItem(text = { Text(followHome) }, onClick = {
                                    expanded = false
                                    controller.assignOutputProfile(row.output, null)
                                })
                                ids.forEachIndexed { index, id ->
                                    DropdownMenuItem(text = { Text(names[index]) }, onClick = {
                                        expanded = false
                                        controller.assignOutputProfile(row.output, id)
                                    })
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) }
        },
    )
}
