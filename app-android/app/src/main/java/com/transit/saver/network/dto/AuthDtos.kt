package com.transit.saver.network.dto

import kotlinx.serialization.Serializable

/**
 * POST /otp-session/start body. Field keys are best-guess from the login UI test IDs
 * (countryCode, phoneNumber) — confirm exact keys + whether a dialCode is needed in the spike.
 */
@Serializable
data class OtpSessionRequest(
    val phoneNumber: String,
    val countryCode: String = "lv",
)

/** OTP session response (likely a session id/reference). Shape unverified until the spike. */
@Serializable
data class OtpSessionResponse(
    val sessionId: String? = null,
    val id: String? = null,
)

/**
 * tokenCredentials for POST /token/{grantType}. Object shape is confirmed from the decompiled
 * MobillyAuthQueryApi; applicationId carries the client API key. For the SMS/OTP grant the
 * userId/password mapping (phone + code) is to be confirmed.
 */
@Serializable
data class TokenCredentials(
    val userId: String,
    val password: String,
    val applicationId: String,
    val accountType: String = "client",
)

/** Token response. Field names unverified until the live spike. */
@Serializable
data class TokenResponse(
    val token: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Long? = null,
)
