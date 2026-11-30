package com.transit.saver.network

import com.transit.saver.network.dto.OtpSessionRequest
import com.transit.saver.network.dto.OtpSessionResponse
import com.transit.saver.network.dto.TokenCredentials
import com.transit.saver.network.dto.TokenResponse
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Mobilly auth API (base https://auth.mobilly.lv), reconstructed from the decompiled
 * MobillyAuthQueryApi. LV numbers (+371) use this SMS OTP flow (authSource "sms").
 * Exact request bodies / grantType are confirmed in the auth spike.
 */
interface MobillyAuthApi {

    /** Step 1: request an SMS code for the given phone number. */
    @POST("otp-session/start")
    suspend fun startOtpSession(
        @Header("mobilly-os") os: String,
        @Body body: OtpSessionRequest,
    ): OtpSessionResponse

    /**
     * Step 2: exchange credentials for a token. grantType is a path segment
     * (e.g. refresh_token / firebase / hash2 / the OTP grant). tokenCredentials.applicationId
     * carries the client API key.
     */
    @POST("token/{grantType}")
    suspend fun getToken(
        @Path("grantType") grantType: String,
        @Body credentials: TokenCredentials,
    ): TokenResponse
}
