package com.transit.saver.data

import com.transit.saver.network.MobillyAuthApi
import com.transit.saver.network.MobillyConfig
import com.transit.saver.network.dto.OtpSessionRequest
import com.transit.saver.network.dto.TokenCredentials
import com.transit.saver.network.dto.TokenResponse

/**
 * Mobilly SMS-OTP login. Flow confirmed against the live API (2026-07-20):
 *  1) requestSms  -> POST auth.mobilly.lv/otp-session/start   (sends the SMS)
 *  2) confirmOtp  -> POST auth.mobilly.lv/token/otp           (returns + stores tokens)
 *  3) refresh     -> POST auth.mobilly.lv/token/refresh_token
 */
class AuthRepository(
    private val authApi: MobillyAuthApi,
    private val tokenStore: TokenStore,
) {
    /** Step 1: ask Mobilly to text an OTP to this number. */
    suspend fun requestSms(rawPhone: String) {
        val phone = MobillyConfig.normalizePhone(rawPhone)
        authApi.startOtpSession(os = "android", body = OtpSessionRequest(phoneNumber = phone))
    }

    /** Step 2: exchange the SMS code for tokens and persist them. */
    suspend fun confirmOtp(rawPhone: String, code: String): TokenResponse {
        val phone = MobillyConfig.normalizePhone(rawPhone)
        val resp = authApi.getToken(
            grantType = MobillyConfig.GRANT_OTP,
            credentials = TokenCredentials(
                userId = phone,
                password = code,
                applicationId = MobillyConfig.API_KEY_VALUE,
            ),
        )
        persist(phone, resp)
        return resp
    }

    /** Refresh the short-lived access token using the stored refresh token. */
    suspend fun refresh(): TokenResponse {
        val phone = tokenStore.phoneNumber ?: error("Not logged in: no stored phone")
        val refresh = tokenStore.refreshToken ?: error("Not logged in: no refresh token")
        val resp = authApi.getToken(
            grantType = MobillyConfig.GRANT_REFRESH,
            credentials = TokenCredentials(
                userId = phone,
                password = refresh,
                applicationId = MobillyConfig.API_KEY_VALUE,
            ),
        )
        persist(phone, resp)
        return resp
    }

    private fun persist(phone: String, resp: TokenResponse) {
        tokenStore.phoneNumber = phone
        resp.accessToken?.let { tokenStore.accessToken = it }
        resp.refreshToken?.let { tokenStore.refreshToken = it }
    }
}
