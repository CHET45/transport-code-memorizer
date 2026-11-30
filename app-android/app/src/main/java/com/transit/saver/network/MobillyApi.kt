package com.transit.saver.network

import com.transit.saver.network.dto.ChargeSourcesResponse
import com.transit.saver.network.dto.CityTicketPurchaseRequest
import com.transit.saver.network.dto.CityTicketRegisterRequest
import com.transit.saver.network.dto.TicketTypesResponse
import com.transit.saver.network.dto.TicketsResponse
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Mobilly v3 city transport endpoints recovered from the official Android client. */
interface MobillyApi {

    @GET("public-transport/city/{city}/ticket-types")
    suspend fun cityTicketTypes(
        @Path("city") city: String,
        @Query("lang") lang: String = "lv",
        @Query("includeDisabled") includeDisabled: Boolean = false,
    ): TicketTypesResponse

    @GET("public-transport/city/{city}/tickets")
    suspend fun cityActiveTickets(@Path("city") city: String): TicketsResponse

    @POST("public-transport/city/{city}/ticket-types")
    suspend fun cityPurchase(
        @Path("city") city: String,
        @Header("Mobilly-Idempotency-Key") idempotencyKey: String,
        @Body body: CityTicketPurchaseRequest,
    ): TicketsResponse

    /**
     * Registration replies with an empty body on success, so we take the raw [Response] and never
     * hand it to the JSON converter (an empty body would otherwise crash kotlinx.serialization with
     * "Cannot read Json element because of unexpected end of the input" even though the ticket was
     * registered). The repository treats any 2xx as success and re-throws real HTTP errors.
     */
    @POST("public-transport/city/{city}/tickets")
    suspend fun cityRegister(
        @Path("city") city: String,
        @Body body: CityTicketRegisterRequest,
    ): Response<ResponseBody>

    @GET("account/charge-sources")
    suspend fun chargeSources(
        @Query("includeIcon") includeIcon: Boolean = false,
    ): ChargeSourcesResponse
}