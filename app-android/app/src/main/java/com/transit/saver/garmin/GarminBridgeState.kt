package com.transit.saver.garmin

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Live status of the watch bridge, published by [GarminBridgeService] and observed by the UI. */
data class GarminBridgeStatus(
    val running: Boolean = false,
    val sdkReady: Boolean = false,
    val deviceName: String? = null,
    val connected: Boolean = false,
    /** null = not checked yet, true/false = watch app install state on the connected device. */
    val watchAppInstalled: Boolean? = null,
    val armedTicket: String? = null,
    val armedCode: String? = null,
    val lastResult: String? = null,
    val lastResultOk: Boolean? = null,
    val error: String? = null,
)

/**
 * Process-wide holder shared between the foreground service and the UI (same process, so a plain
 * singleton on [com.transit.saver.MainApplication] is enough — no IPC needed).
 */
class GarminBridgeState {
    private val _status = MutableStateFlow(GarminBridgeStatus())
    val status: StateFlow<GarminBridgeStatus> = _status

    fun update(transform: (GarminBridgeStatus) -> GarminBridgeStatus) {
        _status.value = transform(_status.value)
    }
}
