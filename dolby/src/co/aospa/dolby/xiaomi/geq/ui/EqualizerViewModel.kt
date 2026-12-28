/*
 * Copyright (C) 2024-26 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.xiaomi.geq.ui

import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import co.aospa.dolby.xiaomi.DolbyConstants.Companion.dlog
import co.aospa.dolby.xiaomi.geq.data.BandGain
import co.aospa.dolby.xiaomi.geq.data.EqualizerRepository
import co.aospa.dolby.xiaomi.geq.data.EqualizerCurve
import co.aospa.dolby.xiaomi.geq.data.Preset
import co.aospa.dolby.xiaomi.geq.data.ToneAdjustment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

const val TAG = "EqViewModel"

// Keep audition history in the editor. Each step captures both Normal and Pro detail.
internal data class EqualizerEdits(
    val past: List<Preset> = emptyList(),
    val future: List<Preset> = emptyList(),
) {
    private fun Preset.snapshot() = copy(bandGains = bandGains.map { it.copy() })

    fun record(current: Preset) = EqualizerEdits((past + current.snapshot()).takeLast(20))

    fun move(current: Preset, redo: Boolean): Pair<Preset, EqualizerEdits>? {
        val step = (if (redo) future else past).lastOrNull() ?: return null
        // Tone tools audition a copy. Returning to a saved sound must never
        // recreate a removed preset or overwrite a different one.
        val target = if (step.isUserDefined && (!current.isUserDefined || step.name != current.name)) {
            Preset(bandGains = step.bandGains, isMutated = true)
        } else step.snapshot()
        val next = if (redo) EqualizerEdits(past + current.snapshot(), future.dropLast(1))
            else EqualizerEdits(past.dropLast(1), future + current.snapshot())
        return target to next
    }
}

class EqualizerViewModel(
    private val repository: EqualizerRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _edits = MutableStateFlow(EqualizerEdits())
    internal val edits = _edits.asStateFlow()
    private val _presets = MutableStateFlow(repository.builtInPresets)
    val presets = _presets.asStateFlow()
    private val _preset = MutableStateFlow(repository.defaultPreset)
    val preset = _preset.asStateFlow()
    private val _proMode = MutableStateFlow(repository.proMode)
    val proMode = _proMode.asStateFlow()
    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()
    private val _hasLoadError = MutableStateFlow(false)
    val hasLoadError = _hasLoadError.asStateFlow()
    private val _hasSaveError = MutableStateFlow(false)
    val hasSaveError = _hasSaveError.asStateFlow()
    val activeProfile = repository.activeProfileFlow
    private val _importedPreset = MutableStateFlow(savedStateHandle.get<Bundle>(STATE_IMPORT)?.toPreset())
    val importedPreset = _importedPreset.asStateFlow()
    private val _transferError = MutableStateFlow(savedStateHandle.get<Boolean>(STATE_TRANSFER_ERROR) ?: false)
    val transferError = _transferError.asStateFlow()

    private var currentProfile = repository.activeProfile
    private var loadedRevision = repository.settingsRevision
    private var loadedEffectGeneration = repository.effectGeneration
    private var editGeneration = 0L
    private var cleared = false
    private var nextNameReservation = 0L
    private val pendingPresetNames = mutableMapOf<Long, String>()
    private val refreshRequests = MutableStateFlow(0L)

    init {
        repository.proModeFlow.onEach { _proMode.value = it }.launchIn(viewModelScope)
        repository.userPresets.onEach { userPresets ->
            _presets.value = userPresets + repository.builtInPresets
            pendingPresetNames.entries.removeAll { pending ->
                userPresets.any { it.name == pending.value }
            }
            if (!_isLoading.value && _preset.value.name == null && !_preset.value.isMutated) {
                _preset.value = resolvePreset(_preset.value.bandGains, _preset.value)
            }
        }.launchIn(viewModelScope)

        viewModelScope.launch {
            combine(
                repository.activeProfileFlow,
                repository.settingsRevisionFlow,
                repository.effectGenerationFlow,
                refreshRequests,
            ) { profile, revision, effectGeneration, _ -> Triple(profile, revision, effectGeneration) }
                .collectLatest { (profile, revision, effectGeneration) ->
                    val generation = editGeneration
                    if (profile != currentProfile || revision != loadedRevision ||
                        effectGeneration != loadedEffectGeneration
                    ) {
                        _isLoading.value = true
                    }
                    _hasLoadError.value = false
                    dlog(TAG, "Loading equalizer: profile=$profile revision=$revision")
                    try {
                        // A quick return to a profile must see its last queued edit.
                        repository.awaitPendingOperations()
                        val gains = repository.getBandGains(profile)
                        if (profile == repository.activeProfile && revision == repository.settingsRevision &&
                            effectGeneration == repository.effectGeneration
                        ) {
                            // A selection made during this read is already visible and
                            // queued for persistence. An older read must not replace it.
                            if (generation == editGeneration) {
                                val previous = _preset.value.takeIf {
                                    profile == currentProfile && revision == loadedRevision
                                }
                                currentProfile = profile
                                loadedRevision = revision
                                loadedEffectGeneration = effectGeneration
                                _edits.value = EqualizerEdits()
                            _preset.value = resolvePreset(gains, previous)
                                _isLoading.value = false
                                dlog(TAG, "Loaded equalizer: profile=$profile preset=${_preset.value.name}")
                            }
                        } else {
                            // A profile switch, reset, or recovery raced the read. Load
                            // the latest snapshot instead of leaving the page in Loading.
                            refreshRequests.value++
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        Log.e(TAG, "Failed to load equalizer for profile $profile", exception)
                        if (profile == repository.activeProfile && revision == repository.settingsRevision &&
                            effectGeneration == repository.effectGeneration && generation == editGeneration) {
                            _hasLoadError.value = true
                            _isLoading.value = false
                        } else if (profile != repository.activeProfile || revision != repository.settingsRevision ||
                            effectGeneration != repository.effectGeneration
                        ) {
                            refreshRequests.value++
                        }
                    }
                }
        }
    }

    private fun resolvePreset(gains: List<BandGain>, previous: Preset? = null): Preset {
        val nativeGains = EqualizerCurve.toNative(gains)
        fun matches(preset: Preset) = EqualizerCurve.toNative(preset.bandGains) == nativeGains
        val named = _presets.value.find {
            it.name == previous?.name && it.isUserDefined == previous?.isUserDefined && matches(it)
        }
        // A reset should resolve to Flat even if a saved custom preset has the
        // same zero gains. Preserve an explicitly selected custom preset above.
        return named ?: repository.builtInPresets.find(::matches)
            ?: _presets.value.find(::matches) ?: Preset(bandGains = nativeGains)
    }

    fun setProMode(enabled: Boolean) {
        if (cleared || enabled == _proMode.value) return
        // This is an editor preference, never an audio operation.
        _proMode.value = enabled
        repository.setProMode(enabled)
    }

    private fun canEdit() = !_isLoading.value && !_hasLoadError.value &&
        currentProfile == repository.activeProfile &&
        loadedRevision == repository.settingsRevision &&
        loadedEffectGeneration == repository.effectGeneration

    private fun enqueueOperation(operation: suspend () -> Unit) {
        repository.enqueueOperation {
            try {
                operation()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to save equalizer settings", exception)
                if (!cleared) {
                    _hasSaveError.value = true
                    refresh()
                }
            }
        }
    }

    private fun applyPreset(
        preset: Preset,
        explicitSelection: Boolean = false,
        newNameReservation: Long? = null,
        history: EqualizerEdits = EqualizerEdits(),
    ) {
        if (cleared || (!explicitSelection && !canEdit())) {
            newNameReservation?.let(pendingPresetNames::remove)
            return
        }
        // A preset/reset is a complete curve, so it can target the current profile
        // even before its old curve has loaded. Band edits still require that load.
        val profile = if (explicitSelection) repository.activeProfile else currentProfile
        val revision = if (explicitSelection) repository.settingsRevision else loadedRevision
        editGeneration++
        currentProfile = profile
        loadedRevision = revision
        loadedEffectGeneration = repository.effectGeneration
        _edits.value = history
        _preset.value = preset
        _hasLoadError.value = false
        _isLoading.value = false
        enqueueOperation {
            var savedName = false
            try {
                // The shared queue keeps this preflight and save together. A
                // rejected duplicate must not first change the native curve.
                if (preset.isUserDefined) {
                    repository.validatePresetSave(preset, isNew = newNameReservation != null)
                }
                if (repository.setBandGains(preset.bandGains, profile, revision) && preset.isUserDefined) {
                    repository.addPreset(preset, isNew = newNameReservation != null)
                    savedName = true
                }
            } finally {
                if (!savedName) newNameReservation?.let(pendingPresetNames::remove)
            }
        }
    }

    fun readImportedPreset(uri: Uri?) {
        if (uri == null || cleared) return
        viewModelScope.launch {
            try {
                val imported = repository.readPreset(uri)
                if (!cleared) {
                    savedStateHandle[STATE_IMPORT] = imported.toTransferState()
                    _importedPreset.value = imported
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to import equalizer preset", exception)
                showTransferError()
            }
        }
    }

    fun dismissImportedPreset() {
        savedStateHandle.set<Bundle?>(STATE_IMPORT, null)
        _importedPreset.value = null
    }

    fun prepareExport(): String? {
        val current = _preset.value
        if (!current.isUserDefined || cleared) return null
        // Store the exact curve selected when the picker opens. A profile switch
        // or activity recreation must not substitute a different current curve.
        savedStateHandle[STATE_EXPORT] = current.toTransferState()
        return "${current.name.orEmpty().replace(' ', '_')}.ldp"
    }

    fun writeExportedPreset(uri: Uri?) {
        val pending = savedStateHandle.get<Bundle>(STATE_EXPORT)?.toPreset()
        savedStateHandle.set<Bundle?>(STATE_EXPORT, null)
        if (uri == null || cleared) return
        if (pending == null) {
            showTransferError()
            return
        }
        repository.enqueueExport {
            try {
                repository.writePreset(uri, pending)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to export equalizer preset", exception)
                showTransferError()
            }
        }
    }

    private fun showTransferError() {
        if (cleared) return
        savedStateHandle[STATE_TRANSFER_ERROR] = true
        _transferError.value = true
    }

    fun dismissTransferError() {
        savedStateHandle[STATE_TRANSFER_ERROR] = false
        _transferError.value = false
    }

    fun dismissSaveError() {
        _hasSaveError.value = false
    }

    fun refresh() {
        _hasLoadError.value = false
        _isLoading.value = true
        refreshRequests.value++
    }

    fun reset() {
        dlog(TAG, "reset()")
        applyPreset(repository.defaultPreset, explicitSelection = true)
    }

    fun setPreset(preset: Preset) {
        dlog(TAG, "setPreset($preset)")
        applyPreset(preset, explicitSelection = true)
    }

    internal val tuningRevision = repository.settingsRevisionFlow

    internal data class Comparison(val revision: Long, val bands: List<BandGain>)
    private val _comparisons = MutableStateFlow<Map<Int, Comparison>>(emptyMap())
    internal val comparisons = _comparisons.asStateFlow()

    internal fun rememberReference(profile: Int, revision: Long) {
        val bands = captureCurve(profile, revision) ?: return
        _comparisons.value = _comparisons.value.filterValues { it.revision == revision } +
            (profile to Comparison(revision, bands))
    }

    internal fun clearReference(profile: Int) {
        _comparisons.value = _comparisons.value - profile
    }

    internal fun swapReference(profile: Int, revision: Long) {
        val reference = _comparisons.value[profile]?.takeIf { it.revision == revision } ?: return
        val current = captureCurve(profile, revision) ?: return
        if (applyTuning(reference.bands, profile, revision)) {
            _comparisons.value = _comparisons.value + (profile to Comparison(revision, current))
        }
    }

    internal fun matchReferenceBand(profile: Int, revision: Long, nativeIndex: Int) {
        val reference = _comparisons.value[profile]?.takeIf { it.revision == revision } ?: return
        val current = captureCurve(profile, revision) ?: return
        val target = reference.bands.getOrNull(nativeIndex) ?: return
        if (current[nativeIndex] == target) return
        applyTuning(current.mapIndexed { i, band -> if (i == nativeIndex) target.copy() else band },
            profile, revision)
    }

    private fun captureCurve(profile: Int, revision: Long): List<BandGain>? {
        if (!canEdit() || currentProfile != profile || loadedRevision != revision) return null
        return _preset.value.bandGains.takeIf(EqualizerCurve::isEditable)?.let(EqualizerCurve::toNative)
    }

    private fun applyTuning(bands: List<BandGain>, profile: Int, revision: Long): Boolean {
        if (!canEdit() || currentProfile != profile || loadedRevision != revision ||
            !EqualizerCurve.isEditable(bands)
        ) return false
        // Audition on an unnamed curve so the user's saved preset remains available.
        applyPreset(Preset(bandGains = bands, isMutated = true), history = _edits.value.record(_preset.value))
        return true
    }

    internal fun adjustTone(tool: ToneAdjustment, profile: Int, revision: Long) {
        val current = _preset.value.bandGains
        if (!EqualizerCurve.isEditable(current)) return
        val adjusted = tool.apply(current)
        if (adjusted != EqualizerCurve.toNative(current)) applyTuning(adjusted, profile, revision)
    }

    fun setGain(index: Int, gain: Int, inProMode: Boolean, profile: Int, revision: Long) {
        if (profile != currentProfile || revision != loadedRevision ||
            inProMode != _proMode.value || !canEdit()
        ) return
        val current = _preset.value
        val nativeGains = EqualizerCurve.toNative(current.bandGains)
        val editorGains = if (inProMode) nativeGains else EqualizerCurve.toStandard(nativeGains)
        if (index !in editorGains.indices) return
        val edited = editorGains.mapIndexed { bandIndex, band ->
            if (bandIndex == index) band.copy(gain = gain.coerceIn(-100, 100)) else band
        }
        val merged = if (inProMode) edited else EqualizerCurve.mergeStandard(nativeGains, edited)
        // Keep legacy ten-band presets in their original format. Once a curve
        // contains Pro detail, retain all twenty values even in the simple view.
        val gainsToSave = if (!inProMode && current.bandGains.size == 10 &&
            EqualizerCurve.toNative(edited) == merged
        ) edited else merged
        if (merged != nativeGains) commitBands(current, gainsToSave)
    }

    private fun commitBands(current: Preset, gains: List<BandGain>) {
        val changed = current.copy(
            name = if (current.isUserDefined) current.name else null,
            bandGains = gains,
            isMutated = true,
        )
        applyPreset(changed, history = _edits.value.record(current))
    }

    internal fun resetBand(index: Int, profile: Int, revision: Long) {
        val bands = captureCurve(profile, revision) ?: return
        val band = bands.getOrNull(index) ?: return
        if (band.gain == 0) return
        commitBands(_preset.value, bands.mapIndexed { i, b -> if (i == index) b.copy(gain = 0) else b })
    }

    internal fun stepHistory(profile: Int, revision: Long, redo: Boolean) {
        if (!canEdit() || currentProfile != profile || loadedRevision != revision) return
        val (target, next) = _edits.value.move(_preset.value, redo) ?: return
        applyPreset(target, history = next)
    }

    private fun validatePresetName(name: String, excluding: Preset? = null): PresetNameValidationError? {
        val normalizedName = name.trim()
        return if (normalizedName.isEmpty()) {
            PresetNameValidationError.NAME_EMPTY
        } else if (_presets.value.any {
                it.name != excluding?.name && it.name?.equals(normalizedName, ignoreCase = true) == true
            } || pendingPresetNames.values.any {
                it != excluding?.name && it.equals(normalizedName, ignoreCase = true)
            }) {
            PresetNameValidationError.NAME_EXISTS
        } else if (normalizedName.length > 50) {
            PresetNameValidationError.NAME_TOO_LONG
        } else null
    }

    fun createNewPreset(name: String): PresetNameValidationError? {
        if (cleared || !canEdit()) return PresetNameValidationError.PROFILE_NOT_READY
        validatePresetName(name)?.let { return it }
        val normalizedName = name.trim()
        val reservation = reservePresetName(normalizedName)
        applyPreset(
            _preset.value.copy(
                name = normalizedName,
                bandGains = if (_proMode.value) EqualizerCurve.toNative(_preset.value.bandGains)
                    else _preset.value.bandGains,
                isUserDefined = true,
                isMutated = false,
            ),
            newNameReservation = reservation,
        )
        return null
    }

    fun importPreset(name: String, bandGains: List<BandGain>): PresetNameValidationError? {
        validatePresetName(name)?.let { return it }
        val normalizedName = name.trim()
        applyPreset(
            Preset(name = normalizedName, bandGains = bandGains, isUserDefined = true),
            explicitSelection = true,
            newNameReservation = reservePresetName(normalizedName),
        )
        return null
    }

    fun renamePreset(preset: Preset, name: String): PresetNameValidationError? {
        val normalizedName = name.trim()
        validatePresetName(normalizedName, excluding = preset)?.let { return it }
        if (normalizedName == preset.name) return null
        val current = _preset.value
        val isActive = current.isUserDefined && current.name == preset.name
        val replacement = (if (isActive) current else preset).copy(
            name = normalizedName,
            isMutated = false,
        )
        val reservation = reservePresetName(normalizedName)
        if (isActive) {
            _edits.value = EqualizerEdits()
            _preset.value = replacement
        }
        enqueueOperation {
            try {
                repository.renamePreset(preset, replacement)
            } catch (exception: Exception) {
                pendingPresetNames.remove(reservation)
                throw exception
            }
        }
        return null
    }

    private fun reservePresetName(name: String): Long {
        val reservation = nextNameReservation++
        pendingPresetNames[reservation] = name
        return reservation
    }

    fun deletePreset(preset: Preset, shouldReset: Boolean = true) {
        val current = _preset.value
        enqueueOperation { repository.removePreset(preset) }
        if (shouldReset && current.isUserDefined && current.name == preset.name) {
            applyPreset(repository.defaultPreset, explicitSelection = true)
        }
    }

    override fun onCleared() {
        // Refresh collectors stop with the ViewModel. The shared repository queue
        // finishes accepted writes and releases their callbacks when they finish.
        cleared = true
        super.onCleared()
    }

    companion object {
        private const val STATE_EXPORT = "equalizer.pendingExport"
        private const val STATE_IMPORT = "equalizer.importedPreset"
        private const val STATE_TRANSFER_ERROR = "equalizer.transferError"

        val Factory = viewModelFactory {
            initializer {
                EqualizerViewModel(
                    repository = EqualizerRepository(
                        this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                    ),
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}

private fun Preset.toTransferState() = Bundle().apply {
    putString("name", name)
    putIntArray("frequencies", bandGains.map { it.band }.toIntArray())
    putIntArray("gains", bandGains.map { it.gain }.toIntArray())
}

private fun Bundle.toPreset(): Preset? {
    val frequencies = getIntArray("frequencies") ?: return null
    val gains = getIntArray("gains") ?: return null
    if (frequencies.size !in listOf(10, 20) || gains.size != frequencies.size) return null
    val bands = frequencies.indices.map { BandGain(frequencies[it], gains[it]) }
    if (!EqualizerCurve.isEditable(bands)) return null
    return Preset(
        name = getString("name"),
        bandGains = bands,
        isUserDefined = true,
    )
}
