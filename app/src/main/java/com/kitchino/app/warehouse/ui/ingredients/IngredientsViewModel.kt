package com.kitchino.app.warehouse.ui.ingredients

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity
import com.kitchino.app.warehouse.data.entity.IngredientCategoryEntity
import com.kitchino.app.warehouse.data.entity.IngredientEntity
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import com.kitchino.app.warehouse.domain.DeleteIngredientUseCase
import com.kitchino.app.warehouse.domain.ForecastUseCase
import com.kitchino.app.warehouse.domain.IngredientDeleteResult
import com.kitchino.app.warehouse.domain.IngredientForecast
import com.kitchino.app.warehouse.domain.MAX_INGREDIENT_NAME_LENGTH
import com.kitchino.app.warehouse.domain.MIN_INGREDIENT_NAME_LENGTH
import com.kitchino.app.warehouse.domain.TEXT_RULES_HINT
import com.kitchino.app.warehouse.domain.WarehouseLimits
import com.kitchino.app.warehouse.domain.WriteOffExpiredUseCase
import com.kitchino.app.warehouse.domain.formatQuantity
import com.kitchino.app.warehouse.domain.isValidIngredientName
import com.kitchino.app.warehouse.domain.maxStockFor
import com.kitchino.app.warehouse.ui.components.CategoryFilterNode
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
private const val MAX_LEAD_TIME_DAYS = 60

private enum class UnitFamily {
    MASS,
    VOLUME,
    PIECE
}

data class IngredientCategoryRef(
    val category: String,
    val subcategory: String
)

data class IngredientsUiState(
    val isLoading: Boolean = true,
    val forecasts: List<IngredientForecast> = emptyList(),
    val categories: Map<Long, IngredientCategoryRef> = emptyMap(),
    val ingredientCategories: List<IngredientCategoryEntity> = emptyList(),
    val ingredientTree: List<CategoryFilterNode> = emptyList(),
    val unitsByCategory: Map<String, List<String>> = emptyMap(),
    val errorMessage: String? = null
) {
    fun shelfLifeDaysFor(category: String): Int =
        IngredientCategoryEntity.shelfLifeDaysFor(category, ingredientCategories)
}

data class SupplyState(
    val isSupplying: Boolean = false,
    val error: String? = null
)

class IngredientsViewModel(
    private val repository: WarehouseRepository,
    private val forecastUseCase: ForecastUseCase,
    private val writeOffExpired: WriteOffExpiredUseCase? = null,
    private val limits: WarehouseLimits = WarehouseLimits.DEFAULT,
    private val deleteIngredientUseCase: DeleteIngredientUseCase
) : ViewModel() {

    private val _refreshTrigger = MutableStateFlow(0L)

    val uiState: StateFlow<IngredientsUiState> = combine(
        repository.observeAllIngredients(),
        repository.observeIngredientCategoryShelfLife(),
        _refreshTrigger
    ) { ingredients, categoryShelfLife, _ ->
        val forecasts = ingredients.mapNotNull { ingredient ->
            forecastUseCase.execute(ingredient.idIngredient)
        }
        IngredientsUiState(
            isLoading = false,
            forecasts = forecasts,
            categories = ingredients.associate { ingredient ->
                ingredient.idIngredient to IngredientCategoryRef(
                    ingredient.category,
                    ingredient.subcategory
                )
            },
            ingredientCategories = categoryShelfLife,
            ingredientTree = buildCategoryTree(ingredients),
            unitsByCategory = buildUnitsByCategory(ingredients),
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

    fun clearSupplyError() {
        _supplyState.value = _supplyState.value.copy(error = null)
    }

    fun addIngredient(
        draft: IngredientDraft,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val trimmedName = draft.name.trim()
        val trimmedUnit = draft.unit.trim()
        val trimmedCategory = draft.category.trim()
        if (trimmedName.isEmpty()) {
            onComplete(false, "Введите название ингредиента")
            return
        }
        if (!isValidIngredientName(trimmedName)) {
            onComplete(
                false,
                "Название ингредиента — от $MIN_INGREDIENT_NAME_LENGTH до " +
                        "$MAX_INGREDIENT_NAME_LENGTH символов, минимум одна буква; " +
                        TEXT_RULES_HINT
            )
            return
        }
        if (trimmedUnit.isEmpty()) {
            onComplete(false, "Выберите единицу измерения")
            return
        }
        if (trimmedCategory.isEmpty()) {
            onComplete(false, "Выберите категорию")
            return
        }
        if (draft.leadTimeDays < 0 || draft.leadTimeDays > MAX_LEAD_TIME_DAYS) {
            onComplete(false, "Срок поставки - от 0 до $MAX_LEAD_TIME_DAYS дней")
            return
        }
        viewModelScope.launch {
            try {
                val ingredients = repository.getAllIngredients()
                val duplicate = ingredients.any { ingredient ->
                    ingredient.name.trim().equals(trimmedName, ignoreCase = true)
                }
                if (duplicate) {
                    onComplete(false, "Ингредиент с таким названием уже есть")
                    return@launch
                }
                val allowedFamilies = familiesForCategory(ingredients, trimmedCategory)
                val requestedFamily = unitFamily(trimmedUnit)
                if (allowedFamilies.isNotEmpty() &&
                    requestedFamily != null &&
                    requestedFamily !in allowedFamilies
                ) {
                    val allowed = unitsForFamilies(allowedFamilies).joinToString(", ")
                    onComplete(
                        false,
                        "Категория «$trimmedCategory» измеряется в $allowed — «$trimmedUnit» не подходит"
                    )
                    return@launch
                }
                repository.insertIngredient(
                    IngredientEntity(
                        name = trimmedName,
                        unit = trimmedUnit,
                        leadTimeDays = draft.leadTimeDays,
                        category = trimmedCategory,
                        subcategory = draft.subcategory.trim()
                    )
                )
                _refreshTrigger.value = _refreshTrigger.value + 1
                onComplete(true, null)
            } catch (e: android.database.SQLException) {
                onComplete(false, e.message ?: "Не удалось добавить ингредиент")
            }
        }
    }

    fun deleteIngredient(
        ingredientId: Long,
        onComplete: (IngredientDeleteResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = deleteIngredientUseCase.execute(ingredientId)
            if (result == IngredientDeleteResult.Deleted) {
                _refreshTrigger.value = _refreshTrigger.value + 1
            }
            onComplete(result)
        }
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
                val ingredient = repository.getIngredientById(ingredientId)
                val unit = ingredient?.unit ?: "г"
                val category = ingredient?.category.orEmpty()
                val maxShelfLife = repository.getShelfLifeDaysForCategory(category)
                if (expirationDays > maxShelfLife) {
                    val message = if (category.isBlank()) {
                        "Срок годности не может быть больше $maxShelfLife дней"
                    } else {
                        "Для категории «$category» срок годности не может быть больше " +
                                "$maxShelfLife дней"
                    }
                    _supplyState.value = SupplyState(isSupplying = false, error = message)
                    onComplete(false, message)
                    return@launch
                }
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

private fun unitFamily(unit: String): UnitFamily? {
    return when (unit.trim().lowercase()) {
        "г", "гр", "грамм", "граммы", "кг", "килограмм", "килограммы" -> UnitFamily.MASS
        "мл", "миллилитр", "миллилитры", "л", "литр", "литры" -> UnitFamily.VOLUME
        "шт", "штука", "штуки", "штук" -> UnitFamily.PIECE
        else -> null
    }
}

private fun unitsOf(family: UnitFamily): List<String> {
    return when (family) {
        UnitFamily.MASS -> listOf("г")
        UnitFamily.VOLUME -> listOf("мл")
        UnitFamily.PIECE -> listOf("шт")
    }
}

private fun familiesForCategory(
    ingredients: List<IngredientEntity>,
    category: String
): Set<UnitFamily> {
    return ingredients
        .filter { it.category.trim().equals(category.trim(), ignoreCase = true) }
        .mapNotNull { unitFamily(it.unit) }
        .toSet()
}

private fun unitsForFamilies(families: Set<UnitFamily>): List<String> {
    return families.flatMap(::unitsOf).distinct().sorted()
}

private fun buildUnitsByCategory(ingredients: List<IngredientEntity>): Map<String, List<String>> {
    return ingredients
        .filter { it.category.isNotEmpty() }
        .map { it.category }
        .distinct()
        .associateWith { category ->
            unitsForFamilies(familiesForCategory(ingredients, category))
        }
}

private fun buildCategoryTree(ingredients: List<IngredientEntity>): List<CategoryFilterNode> {
    return ingredients
        .filter { it.category.isNotEmpty() }
        .groupBy { it.category }
        .map { (category, items) ->
            CategoryFilterNode(
                name = category,
                subcategories = items
                    .map { it.subcategory }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()
            )
        }
        .sortedBy { it.name }
}

class IngredientsViewModelFactory(
    private val repository: WarehouseRepository,
    private val forecastUseCase: ForecastUseCase,
    private val writeOffExpired: WriteOffExpiredUseCase? = null,
    private val limits: WarehouseLimits = WarehouseLimits.DEFAULT,
    private val deleteIngredientUseCase: DeleteIngredientUseCase
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(IngredientsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return IngredientsViewModel(repository, forecastUseCase, writeOffExpired, limits, deleteIngredientUseCase) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}

data class IngredientDraft(
    val name: String,
    val unit: String,
    val category: String,
    val subcategory: String,
    val leadTimeDays: Int
)