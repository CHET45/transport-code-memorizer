package com.transit.saver.ui.purchase

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transit.saver.MainApplication
import com.transit.saver.data.PendingPurchaseAttempt
import com.transit.saver.data.PurchaseCompletion
import com.transit.saver.data.PurchasePhase
import com.transit.saver.data.model.SavedNumber
import com.transit.saver.network.dto.ChargeSourceDto
import com.transit.saver.network.dto.TicketDto
import com.transit.saver.network.dto.TicketTypeDto
import java.io.IOException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

enum class PurchaseBusyStage { LOADING, PURCHASING, REGISTERING, RECOVERING }

sealed interface PurchaseEvent {
    data class Completed(val completion: PurchaseCompletion) : PurchaseEvent
}

data class PurchaseUiState(
    val ticketTypes: List<TicketTypeDto> = emptyList(),
    val chargeSources: List<ChargeSourceDto> = emptyList(),
    val activeTickets: List<TicketDto> = emptyList(),
    val selectedTicketTypeId: String? = null,
    val selectedNumberId: String? = null,
    val confirmationVisible: Boolean = false,
    val busyStage: PurchaseBusyStage? = PurchaseBusyStage.LOADING,
    val pending: PendingPurchaseAttempt? = null,
    val error: String? = null,
)

class PurchaseViewModel(app: Application) : AndroidViewModel(app) {
    private val application = app as MainApplication
    private val ticketsRepository = application.ticketsRepository
    private val numbersRepository = application.numbersRepository

    val numbers: StateFlow<List<SavedNumber>> = numbersRepository.numbers.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    private val _state = MutableStateFlow(
        PurchaseUiState(pending = ticketsRepository.pendingPurchase()),
    )
    val state: StateFlow<PurchaseUiState> = _state

    private val _events = MutableSharedFlow<PurchaseEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<PurchaseEvent> = _events

    init {
        viewModelScope.launch {
            numbers.collect { saved ->
                _state.update { current ->
                    val selected = current.selectedNumberId?.takeIf { id -> saved.any { it.id == id } }
                        ?: saved.firstOrNull()?.id
                    current.copy(selectedNumberId = selected)
                }
            }
        }
        refresh()
    }

    fun refresh() {
        if (_state.value.busyStage in setOf(PurchaseBusyStage.PURCHASING, PurchaseBusyStage.REGISTERING)) return
        viewModelScope.launch {
            _state.update { it.copy(busyStage = PurchaseBusyStage.LOADING, error = null) }
            val results = coroutineScope {
                val types = async { runCatching { ticketsRepository.ticketTypes().tickets } }
                val sources = async { runCatching { ticketsRepository.chargeSources().chargeSources } }
                val active = async { runCatching { ticketsRepository.activeTickets().tickets } }
                Triple(types.await(), sources.await(), active.await())
            }
            val typeResult = results.first
            val sourceResult = results.second
            val activeResult = results.third
            val error = listOf(typeResult, sourceResult, activeResult)
                .firstOrNull { it.isFailure }
                ?.exceptionOrNull()
                ?.let(::readError)
            _state.update { current ->
                val types = typeResult.getOrDefault(current.ticketTypes)
                    .filterNot { it.disabled == true }
                    .sortedBy { it.sortOrder ?: Int.MAX_VALUE }
                val selectedType = current.selectedTicketTypeId
                    ?.takeIf { id -> types.any { it.id == id } }
                    ?: types.firstOrNull { it.id != null && it.price != null }?.id
                current.copy(
                    ticketTypes = types,
                    chargeSources = sourceResult.getOrDefault(current.chargeSources),
                    activeTickets = activeResult.getOrDefault(current.activeTickets)
                        .filterNot { it.expired == true },
                    selectedTicketTypeId = selectedType,
                    busyStage = null,
                    pending = ticketsRepository.pendingPurchase(),
                    error = error,
                )
            }
        }
    }

    fun selectNumber(id: String) = _state.update { it.copy(selectedNumberId = id, error = null) }
    fun selectTicketType(id: String) = _state.update { it.copy(selectedTicketTypeId = id, error = null) }

    fun showConfirmation() {
        if (selectionProblem() == null && _state.value.pending == null) {
            _state.update { it.copy(confirmationVisible = true, error = null) }
        } else {
            _state.update { it.copy(error = selectionProblem() ?: "Сначала заверши предыдущую покупку") }
        }
    }

    fun hideConfirmation() = _state.update { it.copy(confirmationVisible = false) }

    fun confirmPurchase() {
        if (_state.value.busyStage != null) return
        val snapshot = _state.value
        val number = numbers.value.firstOrNull { it.id == snapshot.selectedNumberId }
        val ticketType = snapshot.ticketTypes.firstOrNull { it.id == snapshot.selectedTicketTypeId }
        val privateSource = snapshot.chargeSources.firstOrNull { it.chargeSource == PRIVATE_SOURCE }
        if (number == null || ticketType == null || privateSource == null || snapshot.pending != null) {
            _state.update { it.copy(confirmationVisible = false, error = selectionProblem() ?: "Покупка пока недоступна") }
            return
        }

        _state.update {
            it.copy(
                confirmationVisible = false,
                busyStage = PurchaseBusyStage.PURCHASING,
                error = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                ticketsRepository.startPurchaseAndRegistration(
                    ticketType = ticketType,
                    vehicleNumber = number.number,
                    chargeSource = privateSource.chargeSource,
                )
            }.onSuccess { completion ->
                _state.update {
                    it.copy(
                        busyStage = null,
                        pending = null,
                        activeTickets = it.activeTickets + completion.ticket,
                    )
                }
                _events.emit(PurchaseEvent.Completed(completion))
            }.onFailure { failure ->
                val pending = ticketsRepository.pendingPurchase()
                _state.update {
                    it.copy(
                        busyStage = null,
                        pending = pending,
                        error = purchaseError(failure, pending),
                    )
                }
            }
        }
    }

    fun continuePending() {
        if (_state.value.busyStage != null || ticketsRepository.pendingPurchase() == null) return
        val phase = ticketsRepository.pendingPurchase()?.phase
        _state.update {
            it.copy(
                busyStage = if (phase == PurchasePhase.PURCHASED) PurchaseBusyStage.REGISTERING
                else PurchaseBusyStage.RECOVERING,
                error = null,
            )
        }
        viewModelScope.launch {
            runCatching { ticketsRepository.continuePendingPurchase() }
                .onSuccess { completion ->
                    _state.update { it.copy(busyStage = null, pending = null) }
                    _events.emit(PurchaseEvent.Completed(completion))
                }
                .onFailure { failure ->
                    val pending = ticketsRepository.pendingPurchase()
                    _state.update {
                        it.copy(
                            busyStage = null,
                            pending = pending,
                            error = purchaseError(failure, pending),
                        )
                    }
                }
        }
    }

    private fun selectionProblem(): String? {
        val current = _state.value
        return when {
            current.activeTickets.any { !it.registerTill.isNullOrBlank() && it.registeredAt.isNullOrBlank() } ->
                "Сначала активируй уже купленный разовый билет"
            numbers.value.none { it.id == current.selectedNumberId } -> "Выбери номер транспорта"
            current.ticketTypes.none { it.id == current.selectedTicketTypeId } -> "Выбери тариф"
            current.chargeSources.none { it.chargeSource == PRIVATE_SOURCE } ->
                "Mobilly не подтвердил личный способ оплаты. Обнови данные."
            else -> null
        }
    }

    private fun purchaseError(error: Throwable, pending: PendingPurchaseAttempt?): String {
        if (pending?.phase == PurchasePhase.PURCHASED) {
            return "Билет уже куплен, но не активирован. Повтори активацию — повторной оплаты не будет."
        }
        if (pending != null) {
            return when (error) {
                is IOException -> "Связь прервалась во время покупки. Не создавай новую: безопасно повтори этот же запрос."
                is HttpException -> when (error.code()) {
                    401, 403 -> "Mobilly отклонил сессию. Переподключись и повтори тот же запрос."
                    402 -> "На личном счёте Mobilly недостаточно средств."
                    409 -> "Mobilly ещё обрабатывает покупку. Подожди и повтори проверку."
                    else -> "Mobilly отклонил покупку (код ${error.code()}). Повтор использует тот же ключ и не создаст дубль."
                }
                else -> "Результат покупки не подтверждён. Повтор использует тот же ключ и не создаст дубль."
            }
        }
        return readError(error)
    }

    // SerializationException (a subclass of IllegalArgumentException) is matched first so a raw
    // kotlinx parse message never reaches the UI; curated require()/check() text still passes through.
    private fun readError(error: Throwable): String = when (error) {
        is IOException -> "Нет связи с Mobilly. Проверь интернет и обнови."
        is HttpException -> "Mobilly вернул ошибку ${error.code()}."
        is SerializationException -> "Mobilly вернул неожиданный ответ."
        is IllegalArgumentException, is IllegalStateException ->
            error.message ?: "Не удалось загрузить данные Mobilly"
        else -> "Не удалось загрузить данные Mobilly"
    }

    companion object { private const val PRIVATE_SOURCE = "private" }
}