package com.transit.saver.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class BarcodeDto(
    val data: String? = null,
    val type: String? = null,
)

@Serializable
data class TripDto(
    val time: String? = null,
    val vehicleNumber: String? = null,
    val qrCode: String? = null,
    val expired: Boolean? = null,
)

/** A city ticket returned by Mobilly. All optional fields keep the client forward-compatible. */
@Serializable
data class TicketDto(
    val id: String? = null,
    val typeId: String? = null,
    val ticketTypeId: String? = null,
    val name: String? = null,
    val price: Int? = null,
    val maxUses: Int? = null,
    val validPeriod: Long? = null,
    val purchasedAt: String? = null,
    val registerFrom: String? = null,
    val registerTill: String? = null,
    val registeredAt: String? = null,
    val expiresAt: String? = null,
    val expired: Boolean? = null,
    val displayType: String? = null,
    val vehicleNumber: String? = null,
    val barcode: BarcodeDto? = null,
    val trips: List<TripDto> = emptyList(),
)

@Serializable
data class TicketTypeDto(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val internalName: String? = null,
    val price: Int? = null,
    val validPeriod: Long? = null,
    val canPurchaseMultiple: Boolean? = null,
    val displayType: String? = null,
    val displayGroup: String? = null,
    val sortOrder: Int? = null,
    val disabled: Boolean? = null,
)

@Serializable
data class TicketsResponse(
    val tickets: List<TicketDto> = emptyList(),
    val userId: String? = null,
)

@Serializable
data class TicketTypesResponse(
    val tickets: List<TicketTypeDto> = emptyList(),
)

@Serializable
data class RequestContextDto(
    val key: String,
    val value: String,
)

/** Exact request shape recovered from Mobilly 30.0.4's city purchase action. */
@Serializable
data class CityTicketPurchaseRequest(
    val ticketId: String,
    val ticketCount: Int,
    val amount: Int,
    val chargeSource: String,
    val originTime: String,
    val context: List<RequestContextDto>,
)

/** Exact request shape recovered from Mobilly 30.0.4's city registration action. */
@Serializable
data class CityTicketRegisterRequest(
    val ticketId: String,
    val vehicleNumber: String,
    val originTime: String,
)

@Serializable
data class PaymentMethodDto(
    val id: String? = null,
    val brand: String? = null,
    val title: String? = null,
)

@Serializable
data class ChargeSourceDto(
    val chargeSource: String,
    val title: String? = null,
    val balance: Int? = null,
    val paymentMethods: List<PaymentMethodDto> = emptyList(),
)

@Serializable
data class ChargeSourcesResponse(
    val chargeSources: List<ChargeSourceDto> = emptyList(),
)