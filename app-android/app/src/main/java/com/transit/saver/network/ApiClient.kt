package com.transit.saver.network

import com.transit.saver.data.TokenStore
import com.transit.saver.network.dto.TokenCredentials
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * OkHttp + Retrofit stack. The header interceptor injects the Bearer token + client headers.
 * The main API also auto-refreshes on 401 using the (stable) refresh token from TokenStore —
 * this is why the app can ride Mobilly's session without ever logging Mobilly out.
 */
class ApiClient(private val tokenStore: TokenStore) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }
    private val converter = json.asConverterFactory("application/json".toMediaType())

    private val headerInterceptor = Interceptor { chain ->
        val builder = chain.request().newBuilder()
            .header("User-Agent", MobillyConfig.USER_AGENT)
            .header(MobillyConfig.CLIENT_INFO_HEADER, MobillyConfig.CLIENT_INFO_VALUE)
            .header("mobilly-os", "android")
        tokenStore.accessToken?.let { builder.header("Authorization", "Bearer $it") }
        chain.proceed(builder.build())
    }

    private val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }

    // Cloudflare in front of auth.mobilly.lv rejects OkHttp's default TLS ClientHello (its restricted
    // MODERN_TLS cipher list makes a JA3 that Cloudflare error-1010 bans) → 403 on token refresh.
    // The system TLS stack (what the OS/curl uses) passes, so we let OkHttp use the socket's full
    // platform-default cipher suites + TLS versions instead of its own restricted set. This changes
    // the ClientHello to the normal Android fingerprint that Cloudflare accepts.
    private val systemTls = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
        .allEnabledTlsVersions()
        .allEnabledCipherSuites()
        .build()
    private val connectionSpecs = listOf(systemTls, ConnectionSpec.CLEARTEXT)

    // Auth API — no authenticator (it performs the refresh itself; avoids recursion).
    private val authOkHttp = OkHttpClient.Builder()
        .connectionSpecs(connectionSpecs)
        .addInterceptor(headerInterceptor)
        .addInterceptor(logging)
        .build()

    val auth: MobillyAuthApi = Retrofit.Builder()
        .baseUrl(MobillyConfig.AUTH_BASE)
        .client(authOkHttp)
        .addConverterFactory(converter)
        .build()
        .create(MobillyAuthApi::class.java)

    // Main API — refreshes the access token on 401 and retries once.
    private val apiOkHttp = OkHttpClient.Builder()
        .connectionSpecs(connectionSpecs)
        .addInterceptor(headerInterceptor)
        .addInterceptor(logging)
        .authenticator(RefreshAuthenticator())
        .build()

    val mobilly: MobillyApi = Retrofit.Builder()
        .baseUrl(MobillyConfig.API_BASE)
        .client(apiOkHttp)
        .addConverterFactory(converter)
        .build()
        .create(MobillyApi::class.java)

    /** Mints a fresh access token from the stored (stable) refresh token + phone. */
    private suspend fun refreshAccessToken(): Boolean {
        val phone = tokenStore.phoneNumber ?: return false
        val refresh = tokenStore.refreshToken ?: return false
        return try {
            val resp = auth.getToken(
                grantType = MobillyConfig.GRANT_REFRESH,
                credentials = TokenCredentials(
                    userId = phone,
                    password = refresh,
                    applicationId = MobillyConfig.API_KEY_VALUE,
                ),
            )
            resp.accessToken?.let { tokenStore.accessToken = it }
            !resp.accessToken.isNullOrBlank()
        } catch (e: Exception) {
            false
        }
    }

    private val refreshLock = Any()

    private inner class RefreshAuthenticator : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? = synchronized(refreshLock) {
            if (response.request.header("X-Retry") != null) return@synchronized null

            val requestAuthorization = response.request.header("Authorization")
            val latestToken = tokenStore.accessToken
            if (!latestToken.isNullOrBlank() && requestAuthorization != "Bearer $latestToken") {
                return@synchronized retryWith(response.request, latestToken)
            }

            val refreshed = runBlocking { refreshAccessToken() }
            if (!refreshed) return@synchronized null
            val token = tokenStore.accessToken ?: return@synchronized null
            retryWith(response.request, token)
        }

        private fun retryWith(request: Request, token: String): Request = request.newBuilder()
            .header("Authorization", "Bearer $token")
            .header("X-Retry", "1")
            .build()
    }
}
