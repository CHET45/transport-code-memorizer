package com.transit.saver.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Encrypted storage for auth tokens (Firebase ID token / Mobilly access token).
 * Wired up in Phase 2 once the real auth flow is captured; here it is a safe home
 * for secrets backed by the Android Keystore.
 */
class TokenStore(context: Context) {

    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "transit_saver_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS, null)
        set(value) { prefs.edit().putString(KEY_ACCESS, value).apply() }

    var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH, null)
        set(value) { prefs.edit().putString(KEY_REFRESH, value).apply() }

    /** The account phone in "371XXXXXXXX" form — needed as userId for token refresh. */
    var phoneNumber: String?
        get() = prefs.getString(KEY_PHONE, null)
        set(value) { prefs.edit().putString(KEY_PHONE, value).apply() }

    val isLoggedIn: Boolean get() = !accessToken.isNullOrBlank()

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_PHONE = "phone_number"
    }
}
