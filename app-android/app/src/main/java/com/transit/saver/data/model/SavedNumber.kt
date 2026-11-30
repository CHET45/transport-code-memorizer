package com.transit.saver.data.model

import kotlinx.serialization.Serializable

/** One captured transport code. Repeated codes are valid separate trip events. */
@Serializable
data class SavedNumber(
    val id: String,
    val number: String,
    val savedAtEpochMs: Long = 0L,
    val registeredAtEpochMs: Long? = null,
)