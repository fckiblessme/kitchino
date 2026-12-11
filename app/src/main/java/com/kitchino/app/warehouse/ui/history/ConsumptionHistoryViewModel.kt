package com.kitchino.app.warehouse.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.warehouse.data.dao.HistoryRow
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5000L

class ConsumptionHistoryViewModel(
    repository: WarehouseRepository
) : ViewModel() {

    val rows: StateFlow<List<HistoryRow>> = repository.observeConsumptionHistory()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )
}

class ConsumptionHistoryViewModelFactory(
    private val repository: WarehouseRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ConsumptionHistoryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ConsumptionHistoryViewModel(repository) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}