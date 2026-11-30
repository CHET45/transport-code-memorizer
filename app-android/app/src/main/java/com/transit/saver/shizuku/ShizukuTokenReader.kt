package com.transit.saver.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume
import kotlin.concurrent.thread

/**
 * What we read out of Mobilly's MMKV. The persisted accessToken is stale (Mobilly keeps the fresh
 * one in memory), so we take the long-lived refreshToken + the account phone and mint our own
 * access token via /token/refresh_token. Mobilly's refresh token is STABLE (not rotated on refresh),
 * so refreshing does NOT log Mobilly out — both share one session.
 */
data class MobillyCreds(val refreshToken: String?, val phoneNumber: String?) {
    val isUsable: Boolean get() = !refreshToken.isNullOrBlank() && !phoneNumber.isNullOrBlank()
}

enum class ShizukuStatus { NOT_RUNNING, NEEDS_PERMISSION, READY }

/**
 * Reads Mobilly's session credentials from its MMKV via Shizuku (shell privileges, no root).
 * Requires the debuggable patched Mobilly (so `run-as` works) and Shizuku running + granted.
 */
object ShizukuTokenReader {

    private const val MOBILLY = "lv.mobilly.android"

    // Under `run-as` the working dir is Mobilly's data home. The matching MMKV string can be very
    // large, so cap it before returning through Binder (whose transaction size is limited).
    private const val READ_CMD =
        "run-as $MOBILLY sh -c 'toybox strings files/mmkv/mmkv.default | " +
            "toybox grep -a -m 1 refreshableToken | toybox cut -b 1-8192'"

    fun status(): ShizukuStatus = when {
        !Shizuku.pingBinder() -> ShizukuStatus.NOT_RUNNING
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShizukuStatus.NEEDS_PERMISSION
        else -> ShizukuStatus.READY
    }

    fun requestPermission(requestCode: Int) {
        if (Shizuku.isPreV11() || !Shizuku.pingBinder()) return
        Shizuku.requestPermission(requestCode)
    }

    private fun userServiceArgs(context: Context) =
        Shizuku.UserServiceArgs(ComponentName(context.packageName, ShizukuUserService::class.java.name))
            .daemon(false)
            .processNameSuffix("token_reader")
            .debuggable(false)
            .version(1)

    /** Reads the refreshToken + account phone from Mobilly's MMKV. Returns null on failure. */
    suspend fun readCreds(context: Context): MobillyCreds? {
        if (status() != ShizukuStatus.READY) return null
        val raw = execViaService(context, READ_CMD) ?: return null
        return parse(raw)
    }

    private suspend fun execViaService(context: Context, command: String): String? =
        suspendCancellableCoroutine { cont ->
            val args = userServiceArgs(context)
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    // AIDL calls are synchronous. Never run the shell command on Shizuku's main
                    // callback thread or the Compose UI freezes until the command completes.
                    thread(name = "shizuku-token-reader") {
                        val result = runCatching {
                            IUserService.Stub.asInterface(binder).exec(command)
                        }.getOrNull()
                        if (cont.isActive) cont.resume(result)
                        runCatching { Shizuku.unbindUserService(args, this, true) }
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {}
            }
            runCatching { Shizuku.bindUserService(args, connection) }
                .onFailure { if (cont.isActive) cont.resume(null) }
        }

    private fun parse(raw: String): MobillyCreds? {
        if (raw.startsWith("ERROR:")) return null
        // Anchor to the "refreshToken" field so we never grab some other hex string; the value
        // follows after the escaped `":"` separator. Fallback: the longest 100+ hex run.
        val refresh = Regex("refreshToken[^0-9a-f]{1,8}([0-9a-f]{40,})").find(raw)?.groupValues?.get(1)
            ?: Regex("[0-9a-f]{100,}").find(raw)?.value
        val storedPhone = Regex("phoneNumber[^0-9]{1,16}(\\d{8,11})")
            .find(raw)?.groupValues?.get(1)
        val phone = storedPhone?.let { if (it.startsWith("371")) it else "371$it" }
        if (refresh == null && phone == null) return null
        return MobillyCreds(refresh, phone)
    }
}
