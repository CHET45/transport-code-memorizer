package com.transit.saver.garmin

/**
 * Wire contract shared with the Connect IQ watch app (see the watch-garmin source folder).
 *
 * Messages are plain dictionaries (String -> String/Boolean/Array). The watch [transmit]s a
 * dictionary; the Android SDK delivers it wrapped in a one-element list, so the service reads
 * `message.firstOrNull() as Map`. The phone replies with [ConnectIQ.sendMessage], passing a
 * HashMap that the watch reads back as `PhoneAppMessage.data`.
 *
 * Keep [WATCH_APP_ID] byte-identical to `id=""` in watch-garmin/manifest.xml — it is how the two
 * halves recognise each other.
 */
object GarminProtocol {

    /** Connect IQ application UUID (32 hex chars, no dashes). Must match the watch manifest. */
    const val WATCH_APP_ID = "432230f469ca49039a268ea5bbecdaea"

    const val KEY_TYPE = "type"

    // Watch -> phone
    const val TYPE_HELLO = "hello"       // watch opened / woke: asks for current state
    const val TYPE_ACTIVATE = "activate" // { type, code }: register this vehicle code now

    // Phone -> watch
    const val TYPE_STATE = "state"       // { type, ready, ticket, armedCode, recent[] }
    const val TYPE_RESULT = "result"     // { type, ok, code, message }

    const val KEY_CODE = "code"
    const val KEY_READY = "ready"        // Boolean: an active ticket is available to register
    const val KEY_TICKET = "ticket"      // String: human ticket name shown on the watch
    const val KEY_ARMED_CODE = "armedCode"
    const val KEY_RECENT = "recent"      // Array<String>: recent vehicle codes, newest first
    const val KEY_OK = "ok"              // Boolean: registration succeeded
    const val KEY_MESSAGE = "message"    // String: short status text for the watch

    /** How many recent codes to offer on the watch fallback list. */
    const val RECENT_LIMIT = 8
}
