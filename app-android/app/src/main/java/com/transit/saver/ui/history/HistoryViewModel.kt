package com.transit.saver.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transit.saver.MainApplication
import com.transit.saver.data.model.SavedNumber
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as MainApplication).numbersRepository

    val records: StateFlow<List<SavedNumber>> = repository.numbers.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    fun delete(id: String) = viewModelScope.launch { repository.delete(id) }
}