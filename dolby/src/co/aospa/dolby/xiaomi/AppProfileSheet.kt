/*
 * Copyright (C) 2026 Paranoid Android
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.xiaomi

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import android.widget.ImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppProfileSheet(context: Context, onDismiss: () -> Unit) {
    val hapticView = LocalView.current
    val manager = remember(context) { AppProfileManager(context) }
    var usageAccess by remember { mutableStateOf(manager.hasUsageAccess()) }
    var monitoring by remember { mutableStateOf(manager.isEnabled && manager.hasUsageAccess()) }
    var showSetupGuide by remember { mutableStateOf(!manager.hasDismissedSetupGuide()) }
    var showUsageAccessPrompt by remember { mutableStateOf(false) }
    var showMonitoringConsent by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var gameProfile by remember { mutableStateOf(manager.gameProfile) }
    var assignedOnly by rememberSaveable { mutableStateOf(false) }
    var assignments by remember { mutableStateOf(manager.assignments()) }
    val apps by produceState<List<DolbyApp>?>(null, manager) {
        value = withContext(Dispatchers.IO) { manager.installedApps() }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        usageAccess = manager.hasUsageAccess()
        // Granting Usage Access is separate from opting in to automatic switching.
        // Keep the switch off after returning; the user enables it explicitly here.
        if (!usageAccess) {
            manager.setEnabled(false)
            monitoring = false
            DolbyAppProfileService.stop(context)
        }
    }
    val profileNames = stringArrayResource(R.array.dolby_profile_entries)
    val profileValues = stringArrayResource(R.array.dolby_profile_values)
    val filteredApps = apps.orEmpty().filter { app ->
        (!assignedOnly || app.packageName in assignments) &&
            (app.label.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true))
    }
    val switchSummary = when {
        monitoring && usageAccess -> stringResource(R.string.dolby_app_profiles_switch_on)
        usageAccess -> stringResource(R.string.dolby_app_profiles_switch_off)
        else -> stringResource(R.string.dolby_app_profiles_access_required)
    }
    val setupAccessSummary = stringResource(
        if (usageAccess) R.string.dolby_app_profiles_setup_access_available
        else R.string.dolby_app_profiles_setup_access_needed,
    )
    val setupSummary = stringResource(R.string.dolby_app_profiles_setup_summary) +
        "\n\n" + setupAccessSummary

    LaunchedEffect(manager, usageAccess) {
        if (!usageAccess && manager.isEnabled) {
            // Android can revoke special access independently of this app's preferences.
            manager.setEnabled(false)
            monitoring = false
            DolbyAppProfileService.stop(context)
        }
    }

    fun openUsageAccessSettings() {
        // Opening Settings is an explicit request to allow app monitoring.
        manager.confirmMonitoringConsent()
        showUsageAccessPrompt = false
        launcher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    fun updateAutomaticSwitching(checked: Boolean) {
        hapticView.performDolbyToggleHaptic(checked)
        if (!checked) {
            manager.setEnabled(false)
            DolbyAppProfileService.stop(context)
            monitoring = false
        } else if (!manager.hasUsageAccess()) {
            usageAccess = false
            showUsageAccessPrompt = true
        } else if (!manager.hasMonitoringConsent()) {
            showMonitoringConsent = true
        } else {
            usageAccess = true
            manager.setEnabled(true)
            monitoring = true
            DolbyAppProfileService.start(context)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().fillMaxHeight(0.82f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.dolby_app_profiles),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        IconButton(onClick = {
                            hapticView.performDolbySelectionHaptic()
                            showSetupGuide = true
                        }) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = stringResource(R.string.dolby_app_profiles_help_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.dolby_app_profiles_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = MaterialTheme.shapes.extraLarge,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().toggleable(
                                value = monitoring && usageAccess,
                                role = Role.Switch,
                                onValueChange = ::updateAutomaticSwitching,
                            ).padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(stringResource(R.string.dolby_app_profiles_enable), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    switchSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = monitoring && usageAccess,
                                onCheckedChange = null,
                            )
                        }
                    }
                    FilterChip(
                        selected = assignedOnly,
                        onClick = { assignedOnly = !assignedOnly },
                        label = { Text(stringResource(R.string.dolby_assigned_apps_only)) },
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.dolby_app_profiles_search)) },
                        trailingIcon = if (query.isNotBlank()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = stringResource(R.string.dolby_app_profiles_clear_search),
                                    )
                                }
                            }
                        } else null,
                        shape = MaterialTheme.shapes.large,
                    )
                }
            }
            if (query.isBlank() && !assignedOnly) {
                item(key = "games:default") {
                    AppProfileRow(
                        app = null,
                        selected = gameProfile,
                        profileNames = profileNames,
                        profileValues = profileValues,
                        onSelect = { profile ->
                            hapticView.performDolbySelectionHaptic()
                            manager.gameProfile = profile
                            gameProfile = profile
                            if (monitoring && usageAccess) DolbyAppProfileService.start(context)
                        },
                    )
                }
            }
            if (apps == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    }
                }
            } else if (filteredApps.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.dolby_app_profiles_no_results),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(filteredApps, key = { it.packageName }) { app ->
                AppProfileRow(
                    app = app,
                    selected = assignments[app.packageName],
                    inherited = if (app.isGame) gameProfile else null,
                    profileNames = profileNames,
                    profileValues = profileValues,
                    onSelect = { profile ->
                        hapticView.performDolbySelectionHaptic()
                        manager.setProfile(app.packageName, profile)
                        assignments = manager.assignments()
                        if (monitoring && usageAccess) DolbyAppProfileService.start(context)
                    },
                )
            }
        }
    }

    if (showSetupGuide) {
        DolbyHelpDialog(
            title = stringResource(R.string.dolby_app_profiles_setup_title),
            message = setupSummary,
            onDismiss = {
                manager.dismissSetupGuide()
                showSetupGuide = false
            },
        )
    }

    if (showMonitoringConsent) {
        AlertDialog(
            onDismissRequest = { showMonitoringConsent = false },
            title = { Text(stringResource(R.string.dolby_app_profiles_consent_title)) },
            text = { Text(stringResource(R.string.dolby_app_profiles_consent_summary)) },
            confirmButton = {
                TextButton(onClick = {
                    manager.confirmMonitoringConsent()
                    showMonitoringConsent = false
                    updateAutomaticSwitching(true)
                }) {
                    Text(stringResource(R.string.dolby_app_profiles_consent_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMonitoringConsent = false }) {
                    Text(stringResource(R.string.dolby_app_profiles_setup_not_now))
                }
            },
        )
    }

    if (showUsageAccessPrompt) {
        AlertDialog(
            onDismissRequest = {
                showUsageAccessPrompt = false
            },
            title = { Text(stringResource(R.string.dolby_app_profiles_setup_access_title)) },
            text = { Text(stringResource(R.string.dolby_app_profiles_setup_access_summary)) },
            confirmButton = {
                TextButton(onClick = { openUsageAccessSettings() }) {
                    Text(stringResource(R.string.dolby_app_profiles_grant_access))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUsageAccessPrompt = false
                }) {
                    Text(stringResource(R.string.dolby_app_profiles_setup_not_now))
                }
            },
        )
    }
}

@Composable
private fun AppProfileRow(
    app: DolbyApp?,
    selected: Int?,
    inherited: Int? = null,
    profileNames: Array<String>,
    profileValues: Array<String>,
    onSelect: (Int?) -> Unit,
) {
    val inheritedName = profileNames.getOrNull(profileValues.indexOf(inherited.toString()))
    val defaultLabel = if (inheritedName == null) {
        stringResource(R.string.dolby_app_profiles_follow_default)
    } else {
        stringResource(R.string.dolby_game_inherited, inheritedName)
    }
    val profileLabel = profileNames.getOrNull(profileValues.indexOf(selected.toString())) ?: defaultLabel
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (app != null) AndroidView(
            factory = { viewContext ->
                ImageView(viewContext).apply {
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    setImageDrawable(app.icon)
                    contentDescription = null
                }
            },
            modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.medium),
            update = { it.setImageDrawable(app.icon) },
        )
        Column(Modifier.weight(1f)) {
            Text(app?.label ?: stringResource(R.string.dolby_game_default), style = MaterialTheme.typography.bodyLarge, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.weight(1f).widthIn(max = 168.dp), contentAlignment = Alignment.CenterEnd) {
            Surface(
                onClick = { expanded = true },
                shape = MaterialTheme.shapes.extraLarge,
                color = if (selected == null) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (selected == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Row(
                    Modifier.heightIn(min = 48.dp).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(profileLabel, modifier = Modifier.weight(1f, fill = false), maxLines = 2,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                DropdownMenuItem(
                    text = { Text(defaultLabel) },
                    trailingIcon = if (selected == null) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else null,
                    onClick = { expanded = false; onSelect(null) },
                )
                profileNames.forEachIndexed { index, name ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        trailingIcon = if (profileValues.getOrNull(index) == selected?.toString()) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            expanded = false
                            onSelect(profileValues.getOrNull(index)?.toIntOrNull())
                        },
                    )
                }
            }
        }
    }
}
