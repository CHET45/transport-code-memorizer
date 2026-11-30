package com.transit.saver.ui.shizuku

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transit.saver.MainApplication
import com.transit.saver.shizuku.ShizukuStatus
import com.transit.saver.shizuku.ShizukuTokenReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

data class ShizukuUiState(
    val status: ShizukuStatus = ShizukuStatus.NOT_RUNNING,
    val loading: Boolean = false,
    val connected: Boolean = false,
    val error: String? = null,
)

class ShizukuConnectViewModel(app: Application) : AndroidViewModel(app) {

    private val tokenStore = (app as MainApplication).tokenStore
    private val authRepository = (app as MainApplication).authRepository
    private val _state = MutableStateFlow(ShizukuUiState())
    val state: StateFlow<ShizukuUiState> = _state

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDead = Shizuku.OnBinderDeadListener { refresh() }
    private val permResult = Shizuku.OnRequestPermissionResultListener { _, result ->
        refresh()
        if (result == PackageManager.PERMISSION_GRANTED) connect()
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permResult)
        refresh()
    }

    override fun onCleared() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permResult)
    }

    fun refresh() = _state.update { it.copy(status = ShizukuTokenReader.status()) }

    fun requestPermission() = ShizukuTokenReader.requestPermission(REQUEST_CODE)

    fun connect() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val creds = ShizukuTokenReader.readCreds(getApplication())
            if (creds?.isUsable == true) {
                tokenStore.phoneNumber = creds.phoneNumber
                tokenStore.refreshToken = creds.refreshToken
                // Mint a fresh access token from Mobilly's (stable) refresh token.
                val ok = runCatching { authRepository.refresh() }
                    .map { !it.accessToken.isNullOrBlank() }
                    .getOrDefault(false)
                if (ok) {
                    _state.update { it.copy(loading = false, connected = true) }
                } else {
                    _state.update {
                        it.copy(loading = false, error = "Сессию прочитал, но обновить токен не вышло. Открыт ли Mobilly и залогинен?")
                    }
                }
            } else {
                _state.update {
                    it.copy(loading = false, error = "Не удалось прочитать сессию из Mobilly. Открыт ли патченый Mobilly и залогинен?")
                }
            }
        }
    }

    companion object { const val REQUEST_CODE = 4001 }
}
