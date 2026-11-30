package com.transit.saver.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class PurchaseAttemptTest {
    private val attempt = PendingPurchaseAttempt(
        idempotencyKey = "fixed-idempotency-key",
        ticketTypeId = "ticket-type-1",
        ticketName = "90 minute ticket",
        ticketCount = 1,
        amount = 150,
        chargeSource = "private",
        vehicleNumber = "12345",
        purchaseOriginTime = "2026-08-03T10:00:00Z",
        phase = PurchasePhase.PURCHASE_SENT,
        startedAtEpochMs = 1L,
    )

    @Test
    fun purchaseRequestMatchesOfficialMobillyShape() {
        val body = Json.encodeToJsonElement(attempt.request()).jsonObject
        assertEquals(
            setOf("ticketId", "ticketCount", "amount", "chargeSource", "originTime", "context"),
            body.keys,
        )
        assertEquals("ticket-type-1", body.getValue("ticketId").jsonPrimitive.content)
        assertEquals("150", body.getValue("amount").jsonPrimitive.content)
        assertEquals("private", body.getValue("chargeSource").jsonPrimitive.content)
    }

    @Test
    fun serializationKeepsIdempotencyKeyAndSentPhase() {
        val encoded = Json.encodeToString(attempt)
        val restored = Json.decodeFromString<PendingPurchaseAttempt>(encoded)
        assertEquals(attempt.idempotencyKey, restored.idempotencyKey)
        assertEquals(PurchasePhase.PURCHASE_SENT, restored.phase)
        assertEquals(attempt.request(), restored.request())
    }
}