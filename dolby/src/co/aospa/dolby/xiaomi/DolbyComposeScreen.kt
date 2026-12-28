/*
 * Copyright (C) 2026 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.xiaomi

import android.content.Intent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.DragScope
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Snackbar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import co.aospa.dolby.xiaomi.DolbyConstants.Companion.PREF_BASS
import co.aospa.dolby.xiaomi.geq.ui.EqualizerScreen
import co.aospa.dolby.xiaomi.geq.ui.EqualizerModeControl
import co.aospa.dolby.xiaomi.geq.ui.EqualizerViewModel
import co.aospa.dolby.xiaomi.preference.DolbyPreferenceStore

private enum class DolbyDestination { HOME, EQUALIZER, ADVANCED }

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun DolbyComposeScreen(
    context: Context,
    controller: DolbyController,
    equalizerViewModel: EqualizerViewModel,
    onResetAll: () -> Unit,
) {
    val pagerState = rememberPagerState {
        DolbyDestination.values().size
    }
    val destination = DolbyDestination.values()[pagerState.currentPage]
    val navigationScope = rememberCoroutineScope()
    val pageStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val hapticView = LocalView.current
    var showReset by remember { mutableStateOf(false) }
    var showDeviceProfiles by rememberSaveable { mutableStateOf(false) }
    var expandCurrentOutput by rememberSaveable { mutableStateOf(false) }
    val homeProfile by controller.homeProfile.collectAsState()
    val outputs by controller.deviceProfiles.assignments.collectAsState()
    var showAppProfiles by remember { mutableStateOf(false) }
    val enabled by controller.enabled.collectAsState()
    val profile by controller.activeProfile.collectAsState()
    val source by controller.activeSource.collectAsState()
    val output = outputs.firstOrNull { it.current }
    val settingsRevision by controller.settingsRevision.collectAsState()
    val effectGeneration by controller.effectGeneration.collectAsState()
    LaunchedEffect(pagerState, hapticView) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { hapticView.performDolbySelectionHaptic() }
    }

    val store = remember(context, profile) {
        DolbyPreferenceStore(context).apply { this.profile = profile }
    }
    var bass by remember { mutableStateOf(false) }
    var loadedSettingsKey by remember { mutableStateOf<Triple<Int, Long, Long>?>(null) }
    var failedSettingsKey by remember { mutableStateOf<Triple<Int, Long, Long>?>(null) }
    var settingsRetry by remember { mutableIntStateOf(0) }
    val settingsKey = Triple(profile, settingsRevision, effectGeneration)
    val settingsLoaded = loadedSettingsKey == settingsKey
    val settingsLoadError = failedSettingsKey == settingsKey
    val destinationTitle = when (destination) {
        DolbyDestination.HOME -> R.string.dolby_nav_home
        DolbyDestination.EQUALIZER -> R.string.dolby_nav_equalizer
        DolbyDestination.ADVANCED -> R.string.dolby_nav_advanced
    }

    LaunchedEffect(settingsKey, settingsRetry) {
        val (targetProfile, targetRevision, targetGeneration) = settingsKey
        loadedSettingsKey = null
        failedSettingsKey = null
        try {
            val bassEnabled = withContext(Dispatchers.IO) { controller.getBassEnhancerEnabled(targetProfile) }
            if (controller.activeProfile.value != targetProfile ||
                controller.settingsRevision.value != targetRevision ||
                controller.effectGeneration.value != targetGeneration
            ) return@LaunchedEffect
            bass = bassEnabled
            loadedSettingsKey = settingsKey
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e("DolbySettings", "Unable to read profile $targetProfile", exception)
            if (controller.activeProfile.value == targetProfile &&
                controller.settingsRevision.value == targetRevision &&
                controller.effectGeneration.value == targetGeneration
            ) failedSettingsKey = settingsKey
        }
    }

    fun applySetting(change: () -> Unit): Boolean {
        try {
            change()
            return true
        } catch (exception: Exception) {
            Log.e("DolbySettings", "Unable to apply settings", exception)
            Toast.makeText(context, R.string.dolby_settings_apply_error, Toast.LENGTH_SHORT).show()
            settingsRetry++
            return false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(destinationTitle),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                actions = {
                    if (destination == DolbyDestination.EQUALIZER) {
                        EqualizerModeControl(equalizerViewModel, enabled = enabled)
                    }
                    if (destination == DolbyDestination.HOME) {
                        Surface(
                            modifier = Modifier.padding(end = 8.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            IconButton(
                                onClick = {
                                    hapticView.performDolbySelectionHaptic()
                                    showReset = true
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.dolby_reset_all),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { contentPadding ->
        Box(Modifier.fillMaxSize().padding(contentPadding)) {
            Column(Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                    beyondViewportPageCount = DolbyDestination.values().size - 1,
                ) { pageIndex ->
                    val page = DolbyDestination.values()[pageIndex]
                    pageStateHolder.SaveableStateProvider(page.name) {
                        when (page) {
                            DolbyDestination.HOME -> HomePage(
                                enabled = enabled,
                                profile = profile,
                                homeProfile = homeProfile,
                                outputName = output?.output?.name,
                                assignedProfile = output?.profile,
                                source = source,
                                onDeviceProfilesClick = { expandCurrent ->
                                    expandCurrentOutput = expandCurrent
                                    showDeviceProfiles = true
                                },
                                bass = bass,
                                settingsLoaded = settingsLoaded,
                                settingsLoadError = settingsLoadError,
                                onRetrySettings = { settingsRetry++ },
                                onAppProfilesClick = { showAppProfiles = true },
                                onEnabledChange = { value ->
                                    applySetting {
                                        controller.setDsOnAndPersist(value)
                                        val appProfiles = AppProfileManager(context)
                                        if (appProfiles.isEnabled && appProfiles.hasUsageAccess()) {
                                            if (value) DolbyAppProfileService.start(context)
                                            else DolbyAppProfileService.stop(context)
                                        }
                                    }
                                },
                                onProfileSelected = { selected ->
                                    applySetting {
                                        controller.profile = selected
                                    }
                                },
                                onBassChange = { value ->
                                    applySetting {
                                        synchronized(controller.settingsLock) {
                                            if (controller.enabled.value &&
                                                controller.activeProfile.value == settingsKey.first &&
                                                controller.settingsRevision.value == settingsKey.second &&
                                                controller.effectGeneration.value == settingsKey.third
                                            ) {
                                                controller.setBassEnhancerEnabled(value, settingsKey.first)
                                                store.putBoolean(PREF_BASS, value)
                                                bass = value
                                            }
                                        }
                                    }
                                },
                            )
                            DolbyDestination.EQUALIZER -> EqualizerScreen(
                                viewModel = equalizerViewModel,
                                enabled = enabled,
                                modifier = Modifier.fillMaxSize(),
                                isCurrentPage = !pagerState.isScrollInProgress && pagerState.settledPage == pageIndex,
                                showModeControl = false,
                            )
                            DolbyDestination.ADVANCED -> AdvancedProfileEditor(
                                context = context,
                                controller = controller,
                                enabled = enabled,
                                isCurrentPage = !pagerState.isScrollInProgress && pagerState.settledPage == pageIndex,
                            )
                        }
                    }
                }
                Box(Modifier.onSizeChanged { bottomBarHeightPx = it.height }) {
                    DolbyBottomBar(
                        pagerState = pagerState,
                        onSelect = { selected ->
                            navigationScope.launch { pagerState.animateScrollToPage(selected.ordinal) }
                        },
                    )
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = with(LocalDensity.current) { bottomBarHeightPx.toDp() } + 12.dp,
                    ),
                snackbar = { snackbarData ->
                    Snackbar(
                        snackbarData = snackbarData,
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
            )
        }
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text(stringResource(R.string.dolby_reset_all)) },
            text = { Text(stringResource(R.string.dolby_reset_all_message)) },
            confirmButton = {
                TextButton(onClick = {
                    hapticView.performDolbySelectionHaptic()
                    if (applySetting { onResetAll() }) {
                        navigationScope.launch {
                            snackbarHostState.showSnackbar(context.getString(R.string.dolby_reset_all_feedback))
                        }
                    }
                    showReset = false
                }) { Text(stringResource(R.string.dolby_reset_action)) }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            showDeviceProfiles = false
            showAppProfiles = false
        }
    }
    if (showDeviceProfiles && enabled) {
        DeviceProfileSheet(controller, expandCurrentOutput) { showDeviceProfiles = false }
    }
    if (showAppProfiles && enabled) {
        AppProfileSheet(context = context, onDismiss = { showAppProfiles = false })
    }
}

@Composable
private fun DolbyBottomBar(
    pagerState: PagerState,
    onSelect: (DolbyDestination) -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f)),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(5.dp).clip(RoundedCornerShape(27.dp)),
        ) {
            val itemWidth = maxWidth / DolbyDestination.values().size
            val indicatorWidth = (itemWidth - 8.dp).coerceAtLeast(0.dp)
            val itemWidthPx = with(density) { itemWidth.toPx() }.coerceAtLeast(1f)
            val dragScale by rememberUpdatedState(
                pagerState.layoutInfo.pageSize / itemWidthPx *
                    if (layoutDirection == LayoutDirection.Rtl) -1f else 1f,
            )
            val dragState = remember(pagerState) {
                object : DraggableState {
                    override fun dispatchRawDelta(delta: Float) {
                        pagerState.dispatchRawDelta(delta * dragScale)
                    }

                    override suspend fun drag(
                        dragPriority: MutatePriority,
                        block: suspend DragScope.() -> Unit,
                    ) {
                        // Share the pager's scroll lock so dragging interrupts a tab animation.
                        pagerState.scroll(dragPriority) {
                            val pagerScroll = this
                            val dragScope = object : DragScope {
                                override fun dragBy(pixels: Float) {
                                    pagerScroll.scrollBy(pixels * dragScale)
                                }
                            }
                            dragScope.block()
                        }
                    }
                }
            }
            val boundedPosition = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, DolbyDestination.values().lastIndex.toFloat())
            val travelFraction = (abs(boundedPosition - boundedPosition.roundToInt()) * 2f)
                .coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxWidth().draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        val target = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .roundToInt().coerceIn(0, DolbyDestination.values().lastIndex)
                        pagerState.animateScrollToPage(target)
                    },
                ),
            ) {
                Box(Modifier.matchParentSize()) {
                    Box(
                        Modifier
                            .offset(x = itemWidth * boundedPosition + 4.dp)
                            .width(indicatorWidth)
                            .fillMaxHeight()
                            .padding(vertical = 2.dp)
                            .graphicsLayer { scaleX = 1f + travelFraction * 0.12f }
                            .clip(RoundedCornerShape(27.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    )
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()) {
                    val activeIndex = boundedPosition.roundToInt()
                    BottomBarItem(Modifier.weight(1f), DolbyDestination.HOME, activeIndex, R.drawable.ic_dolby, R.string.dolby_nav_home, onSelect)
                    BottomBarItem(Modifier.weight(1f), DolbyDestination.EQUALIZER, activeIndex, R.drawable.ic_equalizer_24, R.string.dolby_nav_equalizer, onSelect)
                    BottomBarItem(Modifier.weight(1f), DolbyDestination.ADVANCED, activeIndex, R.drawable.ic_tune_24, R.string.dolby_nav_advanced, onSelect)
                }
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    modifier: Modifier,
    item: DolbyDestination,
    selectedIndex: Int,
    icon: Int,
    label: Int,
    onSelect: (DolbyDestination) -> Unit,
) {
    val active = item.ordinal == selectedIndex
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val contentScale by animateFloatAsState(
        targetValue = if (pressed) .96f else 1f,
        animationSpec = tween(120),
        label = "navigation item press",
    )
    val iconColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "navigation item content color",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(27.dp))
            .selectable(
                selected = active,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
                onClick = { onSelect(item) },
            )
            .fillMaxHeight()
            .heightIn(min = 58.dp)
            .graphicsLayer {
                scaleX = contentScale
                scaleY = contentScale
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = iconColor,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HomePage(
    outputName: String?,
    assignedProfile: Int?,
    source: ProfileSource,
    homeProfile: Int,
    onDeviceProfilesClick: (Boolean) -> Unit,
    enabled: Boolean,
    profile: Int,
    bass: Boolean,
    settingsLoaded: Boolean,
    settingsLoadError: Boolean,
    onRetrySettings: () -> Unit,
    onAppProfilesClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onProfileSelected: (Int) -> Unit,
    onBassChange: (Boolean) -> Unit,
) {
    val hapticView = LocalView.current
    val values = stringArrayResource(R.array.dolby_profile_values)
    val entries = stringArrayResource(R.array.dolby_profile_entries)
    val activeName = entries.getOrNull(values.indexOf(profile.toString()))
    val assignedName = entries.getOrNull(values.indexOf(assignedProfile.toString()))
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val colors = MaterialTheme.colorScheme
        val powerColor by animateColorAsState(
            if (enabled) colors.primaryContainer else colors.surfaceContainerHigh,
            label = "Dolby power",
        )
        val radius by animateDpAsState(if (enabled) 18.dp else 32.dp, label = "Power shape")
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
                .background(powerColor).padding(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).toggleable(
                    value = enabled,
                    role = Role.Switch,
                    onValueChange = { value ->
                        hapticView.performDolbyToggleHaptic(value)
                        onEnabledChange(value)
                    },
                ).padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(radius),
                    color = if (enabled) colors.primary else colors.surfaceContainerHighest,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_dolby), null,
                        modifier = Modifier.size(52.dp).padding(12.dp),
                        tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.dolby_enable),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) colors.onPrimaryContainer else colors.onSurface,
                )
                Switch(checked = enabled, onCheckedChange = null)
            }
            if (enabled && activeName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp, 12.dp, 26.dp, 26.dp))
                        .background(colors.surface.copy(alpha = .76f))
                        .then(
                            if (outputName == null) Modifier
                            else Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.dolby_edit_output, outputName),
                            ) { onDeviceProfilesClick(true) }
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(painterResource(profileIcon(profile)), null, Modifier.size(32.dp), tint = colors.primary)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(when (source) {
                                ProfileSource.HOME -> R.string.dolby_source_home
                                ProfileSource.DEVICE -> R.string.dolby_source_device
                                ProfileSource.APP -> R.string.dolby_source_app
                            }),
                            style = MaterialTheme.typography.labelMedium, color = colors.primary,
                        )
                        Text(
                            activeName, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold, color = colors.onSurface,
                        )
                        outputName?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (outputName != null) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
        if (enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ProfilePicker(profile = homeProfile, onSelected = onProfileSelected)
                ProfileAssignmentRow(
                    R.drawable.ic_dolby_spatial_audio, stringResource(R.string.dolby_device_profiles),
                    assignedName?.let { stringResource(R.string.dolby_device_assignment, it) }
                        ?: stringResource(R.string.dolby_device_card_summary),
                    { onDeviceProfilesClick(false) },
                )
                ProfileAssignmentRow(
                    R.drawable.ic_app_profiles_24, stringResource(R.string.dolby_app_profiles),
                    stringResource(R.string.dolby_app_profiles_card_summary), onAppProfilesClick, last = true,
                )
            }
            if (settingsLoaded) {
                SwitchSetting(
                    title = stringResource(R.string.dolby_bass_enhancer),
                    summary = activeName?.let { stringResource(R.string.dolby_bass_profile_summary, it) }
                        ?: stringResource(R.string.dolby_bass_summary),
                    checked = bass,
                    onCheckedChange = onBassChange,
                )
            } else {
                ProfileSettingsStatus(settingsLoadError, onRetrySettings)
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Text(stringResource(R.string.dolby_disabled_summary), Modifier.padding(20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProfileAssignmentRow(
    icon: Int,
    title: String,
    summary: String,
    onClick: () -> Unit,
    last: Boolean = false,
) {
    val view = LocalView.current
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(if (last) RoundedCornerShape(6.dp, 6.dp, 28.dp, 28.dp) else RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(role = Role.Button) {
                view.performDolbySelectionHaptic()
                onClick()
            }.padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SpatialAudioCard() {
    val context = LocalContext.current
    val hapticView = LocalView.current
    val settingsIntent = remember(context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
            null
        } else {
            runCatching {
                val spatializer = context.getSystemService(AudioManager::class.java)?.spatializer
                // Match Sound settings' SpatialAudioParentPreferenceController.
                if (spatializer == null || spatializer.immersiveAudioLevel ==
                    Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE
                ) return@runCatching null

                val packageManager = context.packageManager
                val directIntent = Intent("com.android.settings.action.SPATIAL_AUDIO_SETTINGS")
                    .setPackage("com.android.settings")
                val directActivity = packageManager.resolveActivity(directIntent, 0)?.activityInfo
                if (directActivity?.enabled == true && directActivity.exported) {
                    return@runCatching directIntent
                }

                val component = ComponentName("com.android.settings", "com.android.settings.SubSettings")
                val activity = packageManager.getActivityInfo(component, 0)
                val settingsResources = packageManager.getResourcesForApplication(activity.applicationInfo)
                val hasScreen = settingsResources.getIdentifier(
                    "spatial_audio_settings", "xml", component.packageName,
                ) != 0
                val canOpen = activity.enabled && activity.applicationInfo.enabled &&
                    (activity.exported || activity.applicationInfo.uid == context.applicationInfo.uid)
                if (!hasScreen || !canOpen) return@runCatching null

                Intent().setComponent(component).putExtra(
                    ":settings:show_fragment", "com.android.settings.notification.SpatialAudioSettings",
                )
            }.getOrNull()
        }
    }

    if (settingsIntent != null) {
        Card(
            modifier = Modifier.fillMaxWidth().clickable {
                hapticView.performDolbySelectionHaptic()
                try {
                    context.startActivity(settingsIntent)
                } catch (_: ActivityNotFoundException) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                } catch (_: SecurityException) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                }
            },
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.height(42.dp).width(42.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_dolby_spatial_audio),
                            contentDescription = null,
                            modifier = Modifier.padding(8.dp).fillMaxSize(),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.dolby_spatial_audio_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.dolby_spatial_audio_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun profileIcon(profile: Int) = when (profile) {
    0 -> R.drawable.ic_dolby_profile_dynamic
    1 -> R.drawable.ic_dolby_profile_video
    2 -> R.drawable.ic_dolby_profile_music
    8 -> R.drawable.ic_dolby_profile_voice
    else -> R.drawable.ic_dolby_profile_custom
}

internal fun profileColumns(width: Float, fontScale: Float, count: Int): Int {
    val capacity = ((width + 6f) / (64f * fontScale.coerceAtLeast(1f) + 6f)).toInt()
    // Balance the last row rather than leaving one orphan in a five-profile set.
    return when {
        count <= capacity -> count.coerceAtLeast(1)
        capacity >= 3 -> 3
        else -> capacity.coerceAtLeast(1)
    }
}

@Composable
private fun ProfileTiles(
    entries: Array<String>,
    values: Array<String>,
    profile: Int,
    onSelected: (Int) -> Unit,
) {
    val view = LocalView.current
    val choices = entries.mapIndexedNotNull { index, label ->
        values.getOrNull(index)?.toIntOrNull()?.let { it to label }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = profileColumns(maxWidth.value, LocalDensity.current.fontScale, choices.size)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            choices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (id, label) ->
                        val selected = profile == id
                        val colors = MaterialTheme.colorScheme
                        val radius by animateDpAsState(if (selected) 26.dp else 14.dp, label = "Profile shape")
                        val background by animateColorAsState(
                            if (selected) colors.primary else colors.surfaceContainerHigh,
                            label = "Profile tile",
                        )
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 76.dp)
                                .clip(RoundedCornerShape(radius)).background(background)
                                .selectable(selected, role = Role.RadioButton) {
                                    if (!selected) {
                                        view.performDolbySelectionHaptic()
                                        onSelected(id)
                                    }
                                }.padding(horizontal = 3.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, null, Modifier.size(24.dp), tint = colors.onPrimary)
                            } else {
                                Icon(painterResource(profileIcon(id)), null, Modifier.size(24.dp), tint = colors.primary)
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                                color = if (selected) colors.onPrimary else colors.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun ProfilePicker(
    profile: Int,
    onSelected: (Int) -> Unit,
    editing: Boolean = false,
    modifier: Modifier = Modifier,
    onHelp: (() -> Unit)? = null,
) {
    val hapticView = LocalView.current
    val entries = stringArrayResource(R.array.dolby_profile_entries)
    val values = stringArrayResource(R.array.dolby_profile_values)
    val index = values.indexOf(profile.toString())
    var showProfiles by remember { mutableStateOf(false) }
    if (editing) {
        Surface(
            onClick = {
                hapticView.performDolbySelectionHaptic()
                showProfiles = true
            },
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(profileIcon(profile)), null, Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.dolby_advanced_tune_profile), style = MaterialTheme.typography.labelMedium)
                    Text(entries.getOrNull(index) ?: stringResource(R.string.dolby_advanced_choose_profile),
                        style = MaterialTheme.typography.titleLarge)
                }
                Icon(Icons.Default.ArrowDropDown, null)
            }
        }
    } else {
        Column(
            modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp, 28.dp, 6.dp, 6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dolby_profile_label),
                    modifier = Modifier.weight(1f).padding(start = 6.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { showProfiles = true }) {
                    Icon(Icons.Default.Info, stringResource(R.string.dolby_profile_details),
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
            ProfileTiles(entries, values, profile, onSelected)
            Text(stringResource(R.string.dolby_follow_home_summary),
                modifier = Modifier.padding(start = 6.dp, top = 10.dp, end = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (showProfiles) {
        ModalBottomSheet(
            onDismissRequest = { showProfiles = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(if (editing) R.string.dolby_advanced_choose_profile else R.string.dolby_profile_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (editing && onHelp != null) {
                        IconButton(onClick = onHelp) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = stringResource(R.string.dolby_advanced_help_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Text(
                    stringResource(if (editing) R.string.dolby_advanced_picker_summary else R.string.dolby_profile_picker_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                entries.forEachIndexed { i, label ->
                    val profileValue = values.getOrNull(i)?.toIntOrNull() ?: return@forEachIndexed
                    val selected = profileValue == profile
                    val description = when (profileValue) {
                        0 -> R.string.dolby_profile_dynamic_summary
                        1 -> R.string.dolby_profile_video_summary
                        2 -> R.string.dolby_profile_music_summary
                        8 -> R.string.dolby_profile_voice_summary
                        else -> R.string.dolby_profile_custom_summary
                    }
                    Surface(
                        selected = selected,
                        modifier = Modifier.semantics { role = Role.RadioButton },
                        onClick = {
                            hapticView.performDolbySelectionHaptic()
                            showProfiles = false
                            onSelected(profileValue)
                        },
                        shape = MaterialTheme.shapes.large,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f),
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 82.dp)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.primary,
                            ) {
                                Icon(
                                    painterResource(profileIcon(profileValue)),
                                    contentDescription = null,
                                    modifier = Modifier.padding(12.dp).height(24.dp).width(24.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlowRow(
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(label, style = MaterialTheme.typography.titleMedium)
                                    if (profileValue == 0) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (selected) MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                                else MaterialTheme.colorScheme.secondaryContainer,
                                        ) {
                                            Text(
                                                stringResource(R.string.dolby_profile_recommended),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                    else MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    stringResource(description),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) Icon(Icons.Default.Check, contentDescription = null)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
internal fun AdvancedPage(
    context: Context,
    profile: Int,
    onProfileSelected: (Int) -> Unit,
    enabled: Boolean,
    isCurrentPage: Boolean,
    settingsLoaded: Boolean,
    settingsLoadError: Boolean,
    onRetrySettings: () -> Unit,
    volume: Boolean,
    dialogue: Boolean,
    hpVirtualizer: Boolean,
    spkVirtualizer: Boolean,
    ieq: Int,
    dialogueAmount: Float,
    stereoAmount: Float,
    onIeqChange: (Int) -> Unit,
    onSpeakerVirtualizerChange: (Boolean) -> Unit,
    onHeadphoneVirtualizerChange: (Boolean) -> Unit,
    onDialogueChange: (Boolean) -> Unit,
    onVolumeChange: (Boolean) -> Unit,
    onDialogueAmountChange: (Float) -> Unit,
    onDialogueAmountFinished: () -> Unit,
    onStereoAmountChange: (Float) -> Unit,
    onStereoAmountFinished: () -> Unit,
) {
    val hapticView = LocalView.current
    val profileValues = stringArrayResource(R.array.dolby_profile_values)
    val profileEntries = stringArrayResource(R.array.dolby_profile_entries)
    val profileName = profileEntries.getOrElse(profileValues.indexOf(profile.toString()).coerceAtLeast(0)) {
        profileEntries.firstOrNull().orEmpty()
    }
    var showAdvancedHelp by rememberSaveable { mutableStateOf(false) }
    DolbyFirstUseHelp(
        topic = DolbyHelpTopic.ADVANCED,
        isVisible = isCurrentPage && enabled && settingsLoaded,
    )
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!enabled) {
            InfoCard(stringResource(R.string.dolby_advanced_disabled))
        } else {
            ProfilePicker(
                profile = profile,
                onSelected = onProfileSelected,
                editing = true,
                onHelp = {
                    hapticView.performDolbySelectionHaptic()
                    showAdvancedHelp = true
                },
            )
            if (!settingsLoaded) {
                ProfileSettingsStatus(settingsLoadError, onRetrySettings)
            } else {
                val ieqEntries = stringArrayResource(R.array.dolby_ieq_entries)
                val ieqValues = stringArrayResource(R.array.dolby_ieq_values)
                ChoiceSetting(
                    title = stringResource(R.string.dolby_ieq),
                    summary = stringResource(R.string.dolby_ieq_summary),
                    selected = ieq,
                    entries = ieqEntries,
                    values = ieqValues,
                    onSelected = { ieqValues.getOrNull(it)?.toIntOrNull()?.let(onIeqChange) },
                )
                val stereoSupported = context.resources.getBoolean(R.bool.dolby_stereo_widening_supported)
                val volumeSupported = context.resources.getBoolean(R.bool.dolby_volume_leveler_supported)
                EffectGroup(stringResource(R.string.dolby_surround)) {
                    SwitchSettingRow(
                        Icons.Default.Speaker, stringResource(R.string.dolby_spk_virtualizer),
                        spkVirtualizer, onSpeakerVirtualizerChange,
                    )
                    SwitchSettingRow(
                        Icons.Default.Headphones, stringResource(R.string.dolby_hp_virtualizer),
                        hpVirtualizer, onHeadphoneVirtualizerChange,
                    ) {
                        if (hpVirtualizer && stereoSupported) {
                            StrengthSettingContent(
                                title = stringResource(R.string.dolby_stereo_widening),
                                value = stereoAmount,
                                range = context.resources.getInteger(R.integer.stereo_widening_min).toFloat()..
                                    context.resources.getInteger(R.integer.stereo_widening_max).toFloat(),
                                onValueChange = onStereoAmountChange,
                                onFinished = onStereoAmountFinished,
                            )
                        }
                    }
                }
                EffectGroup(stringResource(if (volumeSupported) R.string.dolby_voice_volume else R.string.dolby_profile_voice)) {
                    SwitchSettingRow(
                        Icons.Default.RecordVoiceOver, stringResource(R.string.dolby_dialogue_enhancer),
                        dialogue, onDialogueChange,
                    ) {
                        if (dialogue) {
                            StrengthSettingContent(
                                title = stringResource(R.string.dolby_dialogue_strength),
                                value = dialogueAmount,
                                range = context.resources.getInteger(R.integer.dialogue_enhancer_min).toFloat()..
                                    context.resources.getInteger(R.integer.dialogue_enhancer_max).toFloat(),
                                onValueChange = onDialogueAmountChange,
                                onFinished = onDialogueAmountFinished,
                            )
                        }
                    }
                    if (volumeSupported) {
                        SwitchSettingRow(
                            Icons.Default.GraphicEq, stringResource(R.string.dolby_volume_leveler),
                            volume, onVolumeChange,
                        )
                    }
                }
            }
        }
        SpatialAudioCard()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.dolby_advanced_profile_summary, profileName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.dolby_advanced_reset_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
    if (showAdvancedHelp) {
        DolbyHelpDialog(
            title = stringResource(R.string.dolby_advanced_help_title),
            message = stringResource(R.string.dolby_advanced_help_message),
            onDismiss = { showAdvancedHelp = false },
        )
    }
}

@Composable
private fun ProfileSettingsStatus(hasError: Boolean, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        if (hasError) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    stringResource(R.string.dolby_settings_load_error),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.dolby_eq_retry))
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.height(24.dp).width(24.dp))
            }
        }
    }
}

@Composable
private fun InfoCard(message: String) {
    Card(shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Text(message, Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChoiceSetting(
    title: String,
    summary: String? = null,
    selected: Int,
    entries: Array<String>,
    values: Array<String>,
    onSelected: (Int) -> Unit,
) {
    val hapticView = LocalView.current
    val index = values.indexOf(selected.toString())
    Card(shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(18.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            summary?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth < 292.dp * LocalDensity.current.fontScale) 1 else 2
                val choices = entries.indices.filter { values.getOrNull(it)?.toIntOrNull() != null }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.chunked(columns).forEach { indices ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            indices.forEach { i ->
                                val active = i == index
                                val colors = MaterialTheme.colorScheme
                                val icon = when (values[i].toInt()) {
                                    0 -> R.drawable.ic_ieq_off
                                    1 -> R.drawable.ic_ieq_detailed
                                    2 -> R.drawable.ic_ieq_balanced
                                    3 -> R.drawable.ic_ieq_warm
                                    else -> R.drawable.ic_equalizer_24
                                }
                                Surface(
                                    modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                                    selected = active,
                                    onClick = {
                                        if (!active) {
                                            hapticView.performDolbySelectionHaptic()
                                            onSelected(i)
                                        }
                                    },
                                    shape = if (active) CircleShape else RoundedCornerShape(16.dp),
                                    color = if (active) colors.secondaryContainer else colors.surfaceContainerHigh,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (active) Icon(Icons.Default.Check, null, Modifier.size(22.dp))
                                        else Icon(painterResource(icon), null, Modifier.size(22.dp))
                                        Text(entries[i], style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchSetting(title: String, summary: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val hapticView = LocalView.current
    Card(shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 86.dp).toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = { value ->
                hapticView.performDolbyToggleHaptic(value)
                onCheckedChange(value)
            },
        )
            .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun EffectGroup(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title, modifier = Modifier.padding(start = 6.dp).semantics { heading() },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) { content() }
    }
}

@Composable
private fun SwitchSettingRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit = {},
) {
    val view = LocalView.current
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainerLow).animateContentSize(),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    view.performDolbyToggleHaptic(it)
                    onCheckedChange(it)
                },
            ).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = if (checked) RoundedCornerShape(14.dp) else CircleShape,
                color = if (checked) colors.primaryContainer else colors.surfaceContainerHigh,
            ) {
                Icon(icon, null, Modifier.size(40.dp).padding(9.dp),
                    tint = if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null)
        }
        content()
    }
}

@Composable
private fun StrengthSettingContent(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    val displayedValue = value.coerceIn(range).roundToInt()
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Surface(
                modifier = Modifier.widthIn(min = 44.dp * LocalDensity.current.fontScale),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    displayedValue.toString(),
                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        DolbySlider(value = displayedValue.toFloat(), onValueChange = { onValueChange(it.roundToInt().toFloat()) },
            valueRange = range,
            steps = (range.endInclusive - range.start).roundToInt().minus(1).coerceAtLeast(0),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
                .semantics {
                    contentDescription = title
                    stateDescription = displayedValue.toString()
                },
            onValueChangeFinished = onFinished,
        )
    }
}
