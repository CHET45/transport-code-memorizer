package com.transit.saver.ui.tickets

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transit.saver.MainApplication
import com.transit.saver.network.dto.TicketDto
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class TicketsUiState(
    val loading: Boolean = false,
    val tickets: List<TicketDto> = emptyList(),
    val rsUserId: String? = null,
    val error: String? = null,
)

class TicketsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as MainApplication).ticketsRepository
    private val _state = MutableStateFlow(TicketsUiState())
    val state: StateFlow<TicketsUiState> = _state

    fun refresh() {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { repo.activeTickets() }
                .onSuccess { response ->
                    _state.update {
                        it.copy(
                            loading = false,
                            tickets = response.tickets.filterNot { ticket -> ticket.expired == true },
                            rsUserId = response.userId,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = when (error) {
                                is IOException -> "Нет связи с Mobilly. Проверь интернет и обнови."
                                is HttpException -> "Mobilly вернул ошибку ${error.code()}."
                                else -> "Не удалось загрузить билеты"
                            },
                        )
                    }
                }
        }
    }
}