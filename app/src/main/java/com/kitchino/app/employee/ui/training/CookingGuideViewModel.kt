package com.kitchino.app.employee.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.core.contracts.ConsumeResult
import com.kitchino.app.core.contracts.WarehouseApi
import com.kitchino.app.employee.data.TrainingProgressEntity
import com.kitchino.app.employee.data.repository.EmployeeRepository
import com.kitchino.app.employee.domain.Sm2Scheduler
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CookingUiState(
    val steps: List<RecipeStepEntity> = emptyList(),
    val index: Int = 0,
    val completedIds: Set<Long> = emptySet(),
    val loading: Boolean = true,
    val submitting: Boolean = false,
    val batchSize: Int = 1,
    val message: String? = null,
    val error: Boolean = false,
    val finished: Boolean = false,
    val reviewing: Boolean = false
) {
    val current: RecipeStepEntity? get() = steps.getOrNull(index)
    val total: Int get() = steps.size
    val completed: Int get() = completedIds.size
    val allStepsDone: Boolean get() = steps.isNotEmpty() && completedIds.size >= steps.size
    val progress: Float get() = if (steps.isEmpty()) 0f else completed.toFloat() / steps.size
}

class CookingGuideViewModel(
    private val repository: EmployeeRepository,
    private val warehouseApi: WarehouseApi,
    private val employeeId: Long,
    private val recipeId: Long,
    private val loadSteps: suspend (Long) -> List<RecipeStepEntity>,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(CookingUiState())
    val uiState: StateFlow<CookingUiState> = _uiState.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        if (employeeId <= 0L) {
            _uiState.value = CookingUiState(loading = false, message = "Сначала войдите в систему", error = true)
            return@launch
        }
        val steps = loadSteps(recipeId).sortedBy { it.stepNumber }
        val stepIds = steps.map { it.idStep }.toSet()
        val completedIds = repository.getEmployeeProgress(employeeId)
            .filter { it.cardId in stepIds && it.repetition > 0 }
            .map { it.cardId }
            .toSet()

        val firstUndone = steps.indexOfFirst { it.idStep !in completedIds }
        _uiState.value = CookingUiState(
            steps = steps,
            index = if (firstUndone == -1) (steps.lastIndex).coerceAtLeast(0) else firstUndone,
            completedIds = completedIds,
            loading = false,
            message = if (steps.isEmpty()) "У рецепта нет шагов приготовления" else null
        )
    }

    fun completeStep() = viewModelScope.launch {
        val state = _uiState.value
        val step = state.current ?: return@launch
        saveProgress(step.idStep, quality = 5)
        _uiState.value = state.copy(
            index = (state.index + 1).coerceAtMost(state.steps.lastIndex),
            completedIds = state.completedIds + step.idStep,
            reviewing = state.reviewing && state.index < state.steps.lastIndex
        )
    }

    fun skipStep() = viewModelScope.launch {
        val state = _uiState.value
        val step = state.current ?: return@launch
        saveProgress(step.idStep, quality = 2)
        _uiState.value = state.copy(
            index = (state.index + 1).coerceAtMost(state.steps.lastIndex),
            reviewing = state.reviewing && state.index < state.steps.lastIndex
        )
    }

    fun startOver() {
        val state = _uiState.value
        if (state.steps.isEmpty()) return
        _uiState.value = state.copy(index = 0, reviewing = true, message = null, error = false)
    }

    fun previousStep() {
        val state = _uiState.value
        if (state.index <= 0) return
        _uiState.value = state.copy(index = state.index - 1)
    }

    fun changeBatchSize(delta: Int) {
        val state = _uiState.value
        _uiState.value = state.copy(batchSize = (state.batchSize + delta).coerceIn(1, 10))
    }

    fun finishCooking() = viewModelScope.launch {
        val state = _uiState.value
        if (state.submitting) return@launch
        _uiState.value = state.copy(submitting = true, message = null, error = false)

        val result = warehouseApi.consumeIngredients(recipeId, state.batchSize)

        _uiState.value = when (result) {
            is ConsumeResult.Success -> state.copy(
                submitting = false,
                finished = true,
                message = "Приготовлено: ${state.batchSize} порц. Ингредиенты списаны, партия создана."
            )
            is ConsumeResult.InsufficientStock -> state.copy(
                submitting = false,
                error = true,
                message = "Не хватает: " + result.missing.joinToString { "${it.name} — ${it.missingAmount} ${it.unit}" }
            )
            ConsumeResult.RecipeNotFound -> state.copy(
                submitting = false,
                error = true,
                message = "Рецепт не найден"
            )
            ConsumeResult.NotPermitted -> state.copy(
                submitting = false,
                error = true,
                message = "Нет права на приготовление блюда"
            )
            is ConsumeResult.DishLimitReached -> state.copy(
                submitting = false,
                error = true,
                message = if (result.perDay) {
                    "За сутки можно приготовить не более ${result.limitPortions} порций этого блюда"
                } else {
                    "На раздаче уже ${result.currentPortions} порций, предел — ${result.limitPortions}"
                }
            )
        }
    }

    private suspend fun saveProgress(stepId: Long, quality: Int) {
        val existing = repository.findProgress(employeeId, stepId)
        val base = existing ?: TrainingProgressEntity(
            employeeId = employeeId,
            cardId = stepId,
            interval = 0,
            factor = 2.5,
            nextReview = 0L,
            repetition = 0
        )
        val updated = Sm2Scheduler.schedule(base, quality, now())
        if (existing == null) repository.addProgress(updated) else repository.updateProgress(updated)
    }
}

class CookingGuideViewModelFactory(
    private val repository: EmployeeRepository,
    private val warehouseApi: WarehouseApi,
    private val employeeId: Long,
    private val recipeId: Long,
    private val loadSteps: suspend (Long) -> List<RecipeStepEntity>
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        CookingGuideViewModel(repository, warehouseApi, employeeId, recipeId, loadSteps) as T
}