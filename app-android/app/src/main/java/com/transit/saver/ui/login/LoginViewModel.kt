package com.transit.saver.ui.login

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transit.saver.MainApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LoginStep { Phone, Code }

data class LoginUiState(
    val phone: String = "",
    val code: String = "",
    val step: LoginStep = LoginStep.Phone,
    val loading: Boolean = false,
    val error: String? = null,
    val loggedIn: Boolean = false,
)

class LoginViewModel(app: Application) : AndroidViewModel(app) {

    private val auth = (app as MainApplication).authRepository
    private val tokenStore = (app as MainApplication).tokenStore

    private val _state = MutableStateFlow(LoginUiState(loggedIn = tokenStore.isLoggedIn))
    val state: StateFlow<LoginUiState> = _state

    fun onPhoneChange(v: String) = _state.update { it.copy(phone = v, error = null) }
    fun onCodeChange(v: String) = _state.update { it.copy(code = v.filter { c -> c.isDigit() }, error = null) }
    fun back() = _state.update { it.copy(step = LoginStep.Phone, code = "", error = null) }

    fun requestSms() {
        val phone = _state.value.phone
        if (phone.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { auth.requestSms(phone) }
                .onSuccess { _state.update { it.copy(loading = false, step = LoginStep.Code) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Не удалось отправить SMS") } }
        }
    }

    fun confirm() {
        val s = _state.value
        if (s.code.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { auth.confirmOtp(s.phone, s.code) }
                .onSuccess { _state.update { it.copy(loading = false, loggedIn = true) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Неверный код") } }
        }
    }
}
