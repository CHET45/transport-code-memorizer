package com.transit.saver.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transit.saver.MainApplication
import com.transit.saver.data.TicketRegistration
import com.transit.saver.data.model.SavedNumber
import com.transit.saver.garmin.ArmedActivation
import com.transit.saver.garmin.GarminBridgeService
import com.transit.saver.garmin.GarminBridgeStatus
import com.transit.saver.network.dto.TicketDto
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

data class HomeUiState(
    val ticketsLoading: Boolean = true,
    val tickets: List<TicketDto> = emptyList(),
    val selectedTicketId: String? = null,
    val saving: Boolean = false,
    val registering: Boolean = false,
    val lastRegistration: TicketRegistration? = null,
    val error: String? = null,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val application = app as MainApplication
    private val numbersRepository = application.numbersRepository
    private val ticketsRepository = application.ticketsRepository
    private val armedStore = application.armedActivationStore

    val numbers: StateFlow<List<SavedNumber>> = numbersRepository.numbers.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state

    // --- Garmin watch bridge ---
    val bridgeStatus: StateFlow<GarminBridgeStatus> = application.garminBridgeState.status
    private val _bridgeEnabled = MutableStateFlow(armedStore.bridgeEnabled)
    val bridgeEnabled: StateFlow<Boolean> = _bridgeEnabled
    private val _armed = MutableStateFlow(armedStore.load())
    val armed: StateFlow<ArmedActivation?> = _armed

    init { refreshTickets() }

    fun setBridgeEnabled(enabled: Boolean) {
        armedStore.bridgeEnabled = enabled
        _bridgeEnabled.value = enabled
        if (enabled) GarminBridgeService.start(application) else GarminBridgeService.stop(application)
    }

    /** Stage the selected ticket + code so a single tap on the watch registers this trip. */
    fun armForWatch(code: String) {
        val ticket = _state.value.tickets.firstOrNull { it.id == _state.value.selectedTicketId }
            ?: _state.value.tickets.firstOrNull()
        val ticketId = ticket?.id
        if (ticketId.isNullOrBlank()) {
            _state.update { it.copy(error = "В Mobilly нет билета, чтобы зарядить часы") }
            return
        }
        val armed = ArmedActivation(
            ticketId = ticketId,
            ticketName = ticket.name ?: "Mobilly",
            code = code.filterNot(Char::isWhitespace),
            armedAtEpochMs = System.currentTimeMillis(),
        )
        armedStore.save(armed)
        _armed.value = armed
        if (_bridgeEnabled.value) GarminBridgeService.pushState(application)
    }

    fun saveOnly(number: String) {
        if (_state.value.saving || _state.value.registering) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true, lastRegistration = null, error = null) }
            numbersRepository.add(number)
            _state.update { it.copy(saving = false) }
        }
    }

    /** One-tap primary flow: save the current code, then register the purchased ticket. */
    fun saveAndRegister(number: String) {
        if (_state.value.saving || _state.value.registering) return
        val ticketId = selectedTicketId()
        if (ticketId == null) {
            _state.update { it.copy(error = "В Mobilly нет купленного билета для регистрации") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(saving = true, registering = true, lastRegistration = null, error = null)
            }
            val record = numbersRepository.add(number)
            _state.update { it.copy(saving = false) }
            if (record == null) {
                _state.update { it.copy(registering = false, error = "Введи код транспорта") }
                return@launch
            }
            performRegistration(record, ticketId)
        }
    }

    fun register(code: SavedNumber) {
        if (_state.value.saving || _state.value.registering || code.savedAtEpochMs <= 0L) return
        val ticketId = selectedTicketId()
        if (ticketId == null) {
            _state.update { it.copy(error = "В Mobilly нет купленного билета для регистрации") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(registering = true, lastRegistration = null, error = null) }
            performRegistration(code, ticketId)
        }
    }

    fun selectTicket(id: String) = _state.update {
        it.copy(selectedTicketId = id, lastRegistration = null, error = null)
    }

    fun refreshTickets() {
        if (_state.value.ticketsLoading && _state.value.tickets.isNotEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(ticketsLoading = true, error = null) }
            runCatching { ticketsRepository.activeTickets() }
                .onSuccess { response ->
                    val tickets = response.tickets.filter { it.expired != true && !it.id.isNullOrBlank() }
                    _state.update { current ->
                        current.copy(
                            ticketsLoading = false,
                            tickets = tickets,
                            selectedTicketId = current.selectedTicketId
                                ?.takeIf { id -> tickets.any { it.id == id } }
                                ?: tickets.firstOrNull()?.id,
                        )
                    }
                }
                .onFailure { failure ->
                    _state.update { it.copy(ticketsLoading = false, error = readError(failure)) }
                }
        }
    }

    fun clearFeedback() = _state.update { it.copy(lastRegistration = null, error = null) }

    private fun selectedTicketId(): String? =
        _state.value.tickets.firstOrNull { it.id == _state.value.selectedTicketId }?.id
            ?: _state.value.tickets.firstOrNull()?.id

    private suspend fun performRegistration(code: SavedNumber, ticketId: String) {
        runCatching {
            ticketsRepository.registerExistingTicket(ticketId = ticketId, vehicleNumber = code.number)
        }.onSuccess { registration ->
            numbersRepository.markRegistered(code.id, registration.registeredAtEpochMs)
            _state.update { it.copy(registering = false, lastRegistration = registration) }
        }.onFailure { failure ->
            _state.update { it.copy(registering = false, error = registrationError(failure)) }
        }
    }

    // SerializationException is a subclass of IllegalArgumentException, so it must be matched first —
    // otherwise a raw kotlinx parse message ("Cannot read Json element ...") would leak to the UI.
    // The require()/check() messages from the repository are curated Russian text meant for the user.
    private fun readError(error: Throwable): String = when (error) {
        is IOException -> "Нет связи с Mobilly. Локальное сохранение кодов доступно."
        is HttpException -> "Mobilly вернул ошибку ${error.code()}."
        is SerializationException -> "Mobilly вернул неожиданный ответ."
        is IllegalArgumentException, is IllegalStateException ->
            error.message ?: "Не удалось проверить билеты Mobilly"
        else -> "Не удалось проверить билеты Mobilly"
    }

    private fun registrationError(error: Throwable): String = when (error) {
        is IOException -> "Связь прервалась. Проверь регистрацию в Mobilly перед повтором."
        is HttpException -> when (error.code()) {
            401, 403 -> "Сессия Mobilly истекла. Переподключись и повтори."
            409 -> "Mobilly считает, что билет уже зарегистрирован."
            else -> "Mobilly отклонил регистрацию (код ${error.code()})."
        }
        is SerializationException -> "Mobilly вернул неожиданный ответ. Проверь регистрацию в приложении Mobilly."
        is IllegalArgumentException, is IllegalStateException ->
            error.message ?: "Не удалось зарегистрировать билет"
        else -> "Не удалось зарегистрировать билет"
    }
}