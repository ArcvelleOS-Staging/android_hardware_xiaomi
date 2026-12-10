// SPDX-License-Identifier: Apache-2.0

package co.aospa.dolby.xiaomi

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class DolbyOutput(val key: String, val name: String)
internal data class OutputAssignment(val output: DolbyOutput, val profile: Int?, val current: Boolean)

// All mutations run under the controller's settings lock.
internal class DeviceProfiles(private val context: Context, private val profileIds: List<Int>) {
    private val audio = context.getSystemService(AudioManager::class.java)!!
    private val prefs = context.getSharedPreferences("dolby_output_profiles", Context.MODE_PRIVATE)
    private val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    private val _assignments = MutableStateFlow<List<OutputAssignment>>(emptyList())
    val assignments = _assignments.asStateFlow()
    private var current: DolbyOutput? = null
    val selectedProfile: Int?
        get() = assignments.value.firstOrNull { it.current }?.profile

    init {
        publish()
    }

    fun refresh(notifiedRoutes: List<AudioDeviceAttributes>? = null) {
        val output = try {
            // Dolby has one global effect. Follow the first media output on duplicated routes.
            (notifiedRoutes ?: audio.getDevicesForAttributes(media)).firstOrNull()?.let(::identify)
        } catch (e: RuntimeException) {
            Log.w("DolbyDeviceProfiles", "Unable to read media route", e)
            return
        }
        setCurrent(output)
    }

    fun clearCurrent() = setCurrent(null)

    private fun setCurrent(output: DolbyOutput?) {
        if (output != current) {
            current = output
            publish()
        }
    }

    fun assign(output: DolbyOutput, profile: Int?) {
        require(profile == null || profile in profileIds)
        val edit = prefs.edit()
        if (profile == null) {
            edit.remove("profile/" + output.key).remove("name/" + output.key)
        } else {
            edit.putInt("profile/" + output.key, profile).putString("name/" + output.key, output.name)
        }
        edit.apply()
        publish()
    }

    private fun publish() {
        val saved = prefs.all
        val remembered = saved.mapNotNull { (key, value) ->
            if (!key.startsWith("profile/") || value !is Int || value !in profileIds) return@mapNotNull null
            val id = key.removePrefix("profile/")
            val name = saved["name/$id"] as? String ?: return@mapNotNull null
            OutputAssignment(DolbyOutput(id, name), value, false)
        }.sortedBy { it.output.name }
        val active = current
        _assignments.value = if (active == null) remembered else {
            val assigned = remembered.firstOrNull { it.output.key == active.key }
            listOf(OutputAssignment(active, assigned?.profile, true)) +
                remembered.filter { it.output.key != active.key }
        }
    }

    private fun identify(route: AudioDeviceAttributes): DolbyOutput? {
        val type = route.type
        val address = route.address
        val bluetooth = type in bluetoothTypes
        if (bluetooth && (!bluetoothAddress.matches(address) || address in placeholderAddresses)) {
            return null
        }
        val name = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE ->
                context.getString(R.string.dolby_output_speaker)
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                context.getString(R.string.dolby_output_wired)
            else -> route.name.ifBlank {
                audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .firstOrNull { it.type == type && it.address == address }
                    ?.productName?.toString().orEmpty()
            }.ifBlank { context.getString(R.string.dolby_output_generic, type) }
        }
        // A2DP and LE Audio can expose the same headset over different transports.
        val key = when {
            bluetooth -> "bt/${address.uppercase(Locale.ROOT)}"
            type == AudioDeviceInfo.TYPE_USB_DEVICE || type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                type == AudioDeviceInfo.TYPE_USB_ACCESSORY -> "$type/$address/$name"
            else -> "$type/$address"
        }
        return DolbyOutput(key, name)
    }

    private companion object {
        val bluetoothAddress = Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")
        val placeholderAddresses = setOf("00:00:00:00:00:00", "02:00:00:00:00:00")
        val bluetoothTypes = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID)
    }
}
