/*
 * Copyright (C) 2026 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.xiaomi

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceAttributes
import android.media.AudioManager
import android.os.Handler
import android.util.Log

/** Tracks output changes for per-device profiles without opening a Bluetooth proxy. */
internal class DolbyRouteMonitor(
    context: Context,
    private val onRouteChanged: (List<AudioDeviceAttributes>?) -> Unit,
) {
    private val context = context.applicationContext
    private val audioManager = context.getSystemService(AudioManager::class.java)!!
    private val handler = Handler(context.mainLooper)
    private val lock = Any()
    private var registration: Registration? = null
    private val mediaAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .build()

    private inner class Registration {
        var pendingRoutes: List<AudioDeviceAttributes>? = null
        val changed = Runnable {
            val routes = synchronized(lock) {
                if (registration !== this) return@Runnable
                pendingRoutes.also { pendingRoutes = null }
            }
            onRouteChanged(routes)
        }

        val routeListener = AudioManager.OnDevicesForAttributesChangedListener { _, routes ->
            dispatchRouteChanged(this, routes)
        }
    }

    fun start() {
        synchronized(lock) {
            if (registration != null) return
            val current = Registration()
            registration = current
            try {
                audioManager.addOnDevicesForAttributesChangedListener(
                    mediaAttributes,
                    context.mainExecutor,
                    current.routeListener,
                )
            } catch (exception: RuntimeException) {
                registration = null
                cleanup(current)
                throw exception
            }
        }
    }

    fun stop() {
        val previous = synchronized(lock) {
            registration.also { registration = null }
        } ?: return
        cleanup(previous)
    }

    private fun dispatchRouteChanged(
        current: Registration,
        routes: List<AudioDeviceAttributes>,
    ) {
        synchronized(lock) {
            if (registration !== current) return
            current.pendingRoutes = routes.toList()
            handler.removeCallbacks(current.changed)
            handler.postDelayed(current.changed, ROUTE_CHANGE_DEBOUNCE_MS)
        }
    }

    private fun cleanup(previous: Registration) {
        handler.removeCallbacks(previous.changed)
        runCatching {
            audioManager.removeOnDevicesForAttributesChangedListener(previous.routeListener)
        }.onFailure { Log.w(TAG, "Unable to unregister media route listener", it) }
    }

    companion object {
        private const val TAG = "DolbyRouteMonitor"
        private const val ROUTE_CHANGE_DEBOUNCE_MS = 500L
    }
}
