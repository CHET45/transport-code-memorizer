package com.transit.saver.data

import android.content.Context
import com.transit.saver.network.dto.CityTicketPurchaseRequest
import com.transit.saver.network.dto.RequestContextDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class PurchasePhase { PREPARED, PURCHASE_SENT, PURCHASED }

/**
 * A durable purchase journal. Once PURCHASE_SENT is persisted, every retry reuses the same
 * Mobilly idempotency key, so a timeout or process death cannot turn into a duplicate charge.
 */
@Serializable
data class PendingPurchaseAttempt(
    val idempotencyKey: String,
    val ticketTypeId: String,
    val ticketName: String,
    val ticketCount: Int,
    val amount: Int,
    val chargeSource: String,
    val vehicleNumber: String,
    val purchaseOriginTime: String,
    val phase: PurchasePhase,
    val purchasedTicketId: String? = null,
    val startedAtEpochMs: Long,
) {
    fun request() = CityTicketPurchaseRequest(
        ticketId = ticketTypeId,
        ticketCount = ticketCount,
        amount = amount,
        chargeSource = chargeSource,
        originTime = purchaseOriginTime,
        context = listOf(RequestContextDto("wasLargeAmountShown", "false")),
    )
}

class PurchaseAttemptStore(context: Context) {
    private val prefs = context.getSharedPreferences("purchase_journal", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): PendingPurchaseAttempt? = prefs.getString(KEY, null)?.let { raw ->
        runCatching { json.decodeFromString<PendingPurchaseAttempt>(raw) }.getOrNull()
    }

    fun save(attempt: PendingPurchaseAttempt) {
        prefs.edit().putString(KEY, json.encodeToString(attempt)).commit()
    }

    fun clear() {
        prefs.edit().remove(KEY).commit()
    }

    private companion object { const val KEY = "pending_purchase" }
}