package com.transit.saver.data

import com.transit.saver.network.MobillyApi
import com.transit.saver.network.MobillyConfig
import com.transit.saver.network.dto.ChargeSourcesResponse
import com.transit.saver.network.dto.CityTicketRegisterRequest
import com.transit.saver.network.dto.TicketDto
import com.transit.saver.network.dto.TicketTypeDto
import com.transit.saver.network.dto.TicketTypesResponse
import com.transit.saver.network.dto.TicketsResponse
import java.time.Instant
import java.util.UUID
import retrofit2.HttpException

/** City-ticket reads plus a crash-safe, idempotent purchase -> registration state machine. */
class TicketsRepository(
    private val api: MobillyApi,
    private val attemptStore: PurchaseAttemptStore,
) {
    suspend fun activeTickets(city: String = MobillyConfig.CITY_RIGA): TicketsResponse =
        api.cityActiveTickets(city)

    suspend fun ticketTypes(city: String = MobillyConfig.CITY_RIGA): TicketTypesResponse =
        api.cityTicketTypes(city)

    suspend fun chargeSources(): ChargeSourcesResponse = api.chargeSources()

    fun pendingPurchase(): PendingPurchaseAttempt? = attemptStore.load()

    /** Registers an already purchased active ticket for the current vehicle. No money is charged. */
    suspend fun registerExistingTicket(
        ticketId: String,
        vehicleNumber: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): TicketRegistration {
        require(ticketId.isNotBlank()) { "Mobilly не вернул идентификатор билета" }
        val normalizedVehicle = vehicleNumber.filterNot(Char::isWhitespace)
        require(normalizedVehicle.isNotBlank() && normalizedVehicle.length <= 32) {
            "Проверь код транспорта"
        }
        registerTicket(
            CityTicketRegisterRequest(
                ticketId = ticketId,
                vehicleNumber = normalizedVehicle,
                originTime = Instant.ofEpochMilli(nowEpochMs).toString(),
            ),
        )
        return TicketRegistration(
            ticketId = ticketId,
            vehicleNumber = normalizedVehicle,
            registeredAtEpochMs = nowEpochMs,
        )
    }

    suspend fun startPurchaseAndRegistration(
        ticketType: TicketTypeDto,
        vehicleNumber: String,
        chargeSource: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): PurchaseCompletion {
        check(attemptStore.load() == null) {
            "Незавершённая покупка уже существует. Сначала восстанови её результат."
        }
        val ticketId = requireNotNull(ticketType.id) { "У тарифа нет идентификатора" }
        val price = requireNotNull(ticketType.price) { "Mobilly не вернул цену тарифа" }
        require(price >= 0) { "Некорректная цена тарифа" }
        val normalizedVehicle = vehicleNumber.filterNot(Char::isWhitespace)
        require(normalizedVehicle.isNotBlank() && normalizedVehicle.length <= 32) {
            "Проверь номер транспорта"
        }
        require(chargeSource.isNotBlank()) { "Не выбран способ оплаты" }

        val attempt = PendingPurchaseAttempt(
            idempotencyKey = UUID.randomUUID().toString(),
            ticketTypeId = ticketId,
            ticketName = ticketType.name ?: "Билет",
            ticketCount = 1,
            amount = price,
            chargeSource = chargeSource,
            vehicleNumber = normalizedVehicle,
            purchaseOriginTime = Instant.ofEpochMilli(nowEpochMs).toString(),
            phase = PurchasePhase.PREPARED,
            startedAtEpochMs = nowEpochMs,
        )
        attemptStore.save(attempt)
        return continuePendingPurchase()
    }

    /** Safe after timeout/process death: reuses the original idempotency key and request body. */
    suspend fun continuePendingPurchase(): PurchaseCompletion {
        var attempt = requireNotNull(attemptStore.load()) { "Незавершённой покупки нет" }

        if (attempt.phase != PurchasePhase.PURCHASED) {
            attempt = attempt.copy(phase = PurchasePhase.PURCHASE_SENT)
            attemptStore.save(attempt)
            val response = api.cityPurchase(
                city = MobillyConfig.CITY_RIGA,
                idempotencyKey = attempt.idempotencyKey,
                body = attempt.request(),
            )
            val ticket = response.tickets.firstOrNull()
                ?: error("Mobilly подтвердил запрос, но не вернул купленный билет")
            val purchasedId = requireNotNull(ticket.id) {
                "Mobilly вернул билет без идентификатора"
            }
            attempt = attempt.copy(
                phase = PurchasePhase.PURCHASED,
                purchasedTicketId = purchasedId,
            )
            attemptStore.save(attempt)
        }

        val purchasedId = requireNotNull(attempt.purchasedTicketId)
        registerTicket(
            CityTicketRegisterRequest(
                ticketId = purchasedId,
                vehicleNumber = attempt.vehicleNumber,
                originTime = Instant.now().toString(),
            ),
        )
        attemptStore.clear()
        return PurchaseCompletion(
            ticket = TicketDto(
                id = purchasedId,
                typeId = attempt.ticketTypeId,
                name = attempt.ticketName,
                price = attempt.amount,
                vehicleNumber = attempt.vehicleNumber,
            ),
            vehicleNumber = attempt.vehicleNumber,
        )
    }

    /**
     * Sends a registration POST. Mobilly answers a successful registration with an empty body, so we
     * never parse it as JSON — any 2xx is success. A real HTTP error is re-thrown so the UI can map
     * it (401/403/409/...).
     */
    private suspend fun registerTicket(body: CityTicketRegisterRequest) {
        val response = api.cityRegister(city = MobillyConfig.CITY_RIGA, body = body)
        if (!response.isSuccessful) {
            throw HttpException(response)
        }
        response.body()?.close()
    }
}

data class PurchaseCompletion(
    val ticket: TicketDto,
    val vehicleNumber: String,
)

data class TicketRegistration(
    val ticketId: String,
    val vehicleNumber: String,
    val registeredAtEpochMs: Long,
)