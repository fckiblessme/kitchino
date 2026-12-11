package com.kitchino.app.warehouse.ui.ingredients

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import com.kitchino.app.warehouse.domain.ForecastUseCase
import com.kitchino.app.warehouse.domain.IngredientForecast
import com.kitchino.app.warehouse.domain.WarehouseLimits
import com.kitchino.app.warehouse.domain.WriteOffExpiredUseCase
import com.kitchino.app.warehouse.domain.formatQuantity
import com.kitchino.app.warehouse.domain.maxStockFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5000L

data class IngredientsUiState(
    val isLoading: Boolean = true,
    val forecasts: List<IngredientForecast> = emptyList(),
    val errorMessage: String? = null
)

data class SupplyState(
    val isSupplying: Boolean = false,
    val error: String? = null
)

class IngredientsViewModel(
    private val repository: WarehouseRepository,
    private val forecastUseCase: ForecastUseCase,
    private val writeOffExpired: WriteOffExpiredUseCase? = null,
    private val limits: WarehouseLimits = WarehouseLimits.DEFAULT
) : ViewModel() {

    private val _refreshTrigger = MutableStateFlow(0L)

    val uiState: StateFlow<IngredientsUiState> = combine(
        repository.observeAllIngredients(),
        _refreshTrigger
    ) { ingredients, _ ->
        val forecasts = ingredients.mapNotNull { ingredient ->
            forecastUseCase.execute(ingredient.idIngredient)
        }
        IngredientsUiState(
            isLoading = false,
            forecasts = forecasts,
            errorMessage = null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = IngredientsUiState()
    )

    private val _supplyState = MutableStateFlow(SupplyState())
    val supplyState: StateFlow<SupplyState> = _supplyState.asStateFlow()

    init {
        viewModelScope.launch {
            writeOffExpired?.execute()
            _refreshTrigger.value = _refreshTrigger.value + 1
        }
    }

    fun clearSupplyState() {
        _supplyState.value = SupplyState()
    }

    fun supplyIngredient(
        ingredientId: Long,
        amount: Double,
        expirationDays: Int,
        onComplete: (Boolean, String?) -> Unit
    ) {
        if (amount <= 0) {
            onComplete(false, "Количество должно быть больше нуля")
            return
        }
        if (expirationDays <= 0) {
            onComplete(false, "Срок годности должен быть больше нуля")
            return
        }
        viewModelScope.launch {
            _supplyState.value = SupplyState(isSupplying = true)
            try {
                val unit = repository.getIngredientById(ingredientId)?.unit ?: "г"
                val maxStock = maxStockFor(unit, limits.maxStockKilograms)
                val currentStock = repository.getTotalStock(ingredientId)
                if (currentStock + amount > maxStock) {
                    val available = (maxStock - currentStock).coerceAtLeast(0.0)
                    val message = "Предел запаса: можно добавить не более " +
                            formatQuantity(available, unit)
                    _supplyState.value = SupplyState(isSupplying = false, error = message)
                    onComplete(false, message)
                    return@launch
                }
                val now = System.currentTimeMillis()
                val batch = IngredientBatchEntity(
                    idIngredient = ingredientId,
                    initialVolume = amount,
                    remainingVolume = amount,
                    receivedAt = now,
                    expirationDate = endOfDay(now + TimeUnit.DAYS.toMillis(expirationDays.toLong())),
                    supplyPricePerUnit = 0.0
                )
                repository.insertBatch(batch)
                _refreshTrigger.value = _refreshTrigger.value + 1
                _supplyState.value = SupplyState(isSupplying = false)
                onComplete(true, null)
            } catch (e: android.database.SQLException) {
                _supplyState.value = SupplyState(isSupplying = false, error = e.message)
                onComplete(false, e.message ?: "Ошибка пополнения")
            }
        }
    }

    private fun endOfDay(millis: Long): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = millis
        calendar.set(Calendar.HOUR_OF_DAY, 23)
        calendar.set(Calendar.MINUTE, 59)
        calendar.set(Calendar.SECOND, 59)
        calendar.set(Calendar.MILLISECOND, 999)
        return calendar.timeInMillis
    }
}

class IngredientsViewModelFactory(
    private val repository: WarehouseRepository,
    private val forecastUseCase: ForecastUseCase,
    private val writeOffExpired: WriteOffExpiredUseCase? = null,
    private val limits: WarehouseLimits = WarehouseLimits.DEFAULT
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(IngredientsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return IngredientsViewModel(repository, forecastUseCase, writeOffExpired, limits) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}