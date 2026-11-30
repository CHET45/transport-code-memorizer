package com.transit.saver.network

import com.transit.saver.BuildConfig

/**
 * Mobilly endpoints and client constants. Base URLs and API keys are authoritative —
 * taken from the app's embedded Expo config (assets/app.config → extra.*), verified
 * against live probes on 2026-07-20. See mobilly_api/FINDINGS.md for the full picture.
 */
object MobillyConfig {
    // --- Base endpoints (authoritative) ---
    const val API_BASE = "https://api.mobilly.lv/v3/"
    const val AUTH_BASE = "https://auth.mobilly.lv/"              // web auth (Firebase countries only)
    const val PRODUCT_CATALOG_GRAPHQL = "https://pc.mobilly.lv/api/graphql"
    const val PRODUCT_CATALOG_REST = "https://pc.mobilly.lv/v2/api/"
    const val MANS_MOBILLY_BASE = "https://mans.mobilly.lv/"
    const val MOBIPAY_BASE = "https://mpay.mobilly.lv/"
    const val PIAB_BASE = "https://api.mpay.lv/v1/"

    const val OFFICIAL_PACKAGE = "lv.mobilly.android"

    /** RS e-ticket app-link — the official app claims this URL (autoVerify), so it opens that screen. */
    const val RS_ETICKET_DEEPLINK = "https://mobilly.lv/rigas-satiksmes-elektroniska-bilete"

    /** {city} path segment for the city-transport ticket API. TODO(confirm via live capture). */
    const val CITY_RIGA = "riga"

    // --- Client identity ---
    // Static client API key shipped in the official Android app (extra.MOBILLY_API_KEY_ANDROID).
    // Injected from local.properties (mobilly.apiKey) via BuildConfig so the real value stays out of
    // source control. See README for how to obtain it. NOTE: header NAME not yet confirmed —
    // /app/ping and /app/config answer without it. Best guesses: "Api-Key" / "apiKey".
    val API_KEY_VALUE = BuildConfig.MOBILLY_API_KEY
    const val API_KEY_HEADER = "Api-Key" // TODO(confirm via capture)

    // Confirmed client header used by the app's request builder. Exact value format is a guess.
    const val CLIENT_INFO_HEADER = "X-Client-Info"
    const val CLIENT_INFO_VALUE = "mobilly/30.0.8 android"

    // Non-default User-Agent so requests don't advertise themselves as "okhttp/x.y". The actual
    // Cloudflare-1010 bypass on auth.mobilly.lv is the TLS ConnectionSpec in ApiClient; this is a
    // defensive complement in case a UA-based rule is added later.
    const val USER_AGENT = "Mobilly/30.0.8 (Android)"

    // Auth model: LV numbers => authSource "sms" (CONFIRMED working, 2026-07-20).
    // Grant types for POST /token/{grantType}:
    const val GRANT_OTP = "otp"
    const val GRANT_REFRESH = "refresh_token"

    /** Normalizes a user-entered LV number to the "371XXXXXXXX" form the auth API requires. */
    fun normalizePhone(input: String): String {
        val digits = input.filter { it.isDigit() }
        return when {
            digits.startsWith("371") -> digits
            digits.length == 8 -> "371$digits" // local LV mobile, e.g. 2XXXXXXX
            else -> digits
        }
    }
}
