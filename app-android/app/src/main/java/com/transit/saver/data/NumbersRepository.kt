package com.transit.saver.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.transit.saver.data.model.SavedNumber
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "transit_saver")

/** Persistent chronological journal of transport codes. */
class NumbersRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val numbersKey = stringPreferencesKey("saved_numbers_json")

    val numbers: Flow<List<SavedNumber>> = context.dataStore.data.map { prefs ->
        orderSavedNumbers(decode(prefs[numbersKey]))
    }

    /** Always creates a new trip record, even when the same code was used before. */
    suspend fun add(number: String, nowMs: Long = System.currentTimeMillis()): SavedNumber? {
        val normalized = number.filterNot(Char::isWhitespace)
        if (normalized.isEmpty()) return null
        val record = SavedNumber(
            id = UUID.randomUUID().toString(),
            number = normalized,
            savedAtEpochMs = nowMs,
        )
        mutate { current -> current + record }
        return record
    }

    suspend fun delete(id: String) = mutate { current -> current.filterNot { it.id == id } }

    suspend fun markRegistered(id: String, registeredAtEpochMs: Long) = mutate { current ->
        current.map { item ->
            if (item.id == id) item.copy(registeredAtEpochMs = registeredAtEpochMs) else item
        }
    }

    private suspend fun mutate(transform: (List<SavedNumber>) -> List<SavedNumber>) {
        context.dataStore.edit { prefs ->
            prefs[numbersKey] = json.encodeToString(transform(decode(prefs[numbersKey])))
        }
    }

    private fun decode(raw: String?): List<SavedNumber> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<SavedNumber>>(raw) }.getOrDefault(emptyList())
}

/** New records sort by timestamp; legacy records preserve insertion order, newest first. */
internal fun orderSavedNumbers(items: List<SavedNumber>): List<SavedNumber> =
    items.withIndex()
        .sortedWith { left, right ->
            val leftTime = left.value.savedAtEpochMs
            val rightTime = right.value.savedAtEpochMs
            when {
                leftTime > 0L && rightTime > 0L -> rightTime.compareTo(leftTime)
                leftTime > 0L -> -1
                rightTime > 0L -> 1
                else -> right.index.compareTo(left.index)
            }
        }
        .map { it.value }