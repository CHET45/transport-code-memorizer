package com.transit.saver.garmin

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The activation the watch will fire: which purchased Mobilly ticket to register, plus a default
 * vehicle code. The watch may override [code] by picking another recent code, but [ticketId] is
 * always the ticket charged-free-registered. `code` may be blank if the user armed only a ticket.
 */
@Serializable
data class ArmedActivation(
    val ticketId: String,
    val ticketName: String,
    val code: String = "",
    val armedAtEpochMs: Long = 0L,
)

/** Durable single-slot store for the currently armed activation. Small + synchronous by design. */
class ArmedActivationStore(context: Context) {
    private val prefs = context.getSharedPreferences("garmin_armed", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): ArmedActivation? = prefs.getString(KEY, null)?.let { raw ->
        runCatching { json.decodeFromString<ArmedActivation>(raw) }.getOrNull()
    }

    fun save(activation: ArmedActivation) {
        prefs.edit().putString(KEY, json.encodeToString(activation)).commit()
    }

    fun clear() {
        prefs.edit().remove(KEY).commit()
    }

    /** Whether the user turned the watch bridge on; drives auto-start when the app opens. */
    var bridgeEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).commit()
        }

    private companion object {
        const val KEY = "armed_activation"
        const val KEY_ENABLED = "bridge_enabled"
    }
}
