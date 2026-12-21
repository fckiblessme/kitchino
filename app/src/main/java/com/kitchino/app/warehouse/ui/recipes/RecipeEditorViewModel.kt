package com.kitchino.app.warehouse.ui.recipes

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import com.kitchino.app.warehouse.domain.DeleteRecipeUseCase
import com.kitchino.app.warehouse.domain.MAX_RECIPE_STEPS
import com.kitchino.app.warehouse.domain.RecipeAttributes
import com.kitchino.app.warehouse.domain.RecipeCompositionDraft
import com.kitchino.app.warehouse.domain.RecipeDraft
import com.kitchino.app.warehouse.domain.RecipeStepDraft
import com.kitchino.app.warehouse.domain.RecipeValidationError
import com.kitchino.app.warehouse.domain.SaveRecipeResult
import com.kitchino.app.warehouse.domain.SaveRecipeUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal

private const val MAX_NAME_LENGTH = 80
private const val MAX_DESCRIPTION_LENGTH = 600
private const val MAX_TEXT_LENGTH = 60
private const val MAX_AMOUNT_LENGTH = 6
private const val MAX_FRACTION_LENGTH = 3
private const val MAX_PRICE_TEXT_LENGTH = 12

data class IngredientOption(
    val id: Long,
    val name: String,
    val unit: String,
    val category: String = "",
    val subcategory: String = ""
)


data class CompositionRow(
    val rowId: Long,
    val ingredientId: Long? = null,
    val amount: String = ""
)

data class StepRow(
    val rowId: Long,
    val text: String = ""
)

enum class RecipeEditorStatus {
    LOADING,
    NEW,
    READY,
    MISSING
}

sealed interface RecipeEditorError {

    data class Invalid(val reason: RecipeValidationError) : RecipeEditorError

    data class Storage(val message: String) : RecipeEditorError
}

data class RecipeEditorUiState(
    val attributes: RecipeAttributes = RecipeAttributes(),
    val priceText: String = "",
    val priceError: String? = null,
    val ingredients: List<IngredientOption> = emptyList(),
    val dishTypes: List<String> = emptyList(),
    val allTechnologies: List<String> = emptyList(),
    val allowedTechnologies: List<String> = emptyList(),
    val composition: List<CompositionRow> = emptyList(),
    val steps: List<StepRow> = emptyList(),
    val status: RecipeEditorStatus = RecipeEditorStatus.LOADING,
    val isSaving: Boolean = false,
    val error: RecipeEditorError? = null
) {
    val canSave: Boolean
        get() = attributes.dishName.isNotBlank() &&
                attributes.category.isNotBlank() &&
                attributes.cookingTechnology.isNotBlank() &&
                composition.isNotEmpty() &&
                composition.all { row ->
                    row.ingredientId != null && row.amount.isNotBlank()
                } &&
                steps.isNotEmpty() &&
                steps.all { row -> row.text.isNotBlank() } &&
                steps.size <= MAX_RECIPE_STEPS
}


class RecipeEditorViewModel(
    private val recipeId: Long,
    private val repository: WarehouseRepository,
    private val saveRecipeUseCase: SaveRecipeUseCase,
    private val deleteRecipeUseCase: DeleteRecipeUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecipeEditorUiState())
    val uiState: StateFlow<RecipeEditorUiState> = _uiState.asStateFlow()

    private var nextRowId = 1L

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val ingredients = repository.observeAllIngredients().first().map { entity ->
                IngredientOption(
                    id = entity.idIngredient,
                    name = entity.name,
                    unit = entity.unit,
                    category = entity.category,
                    subcategory = entity.subcategory
                )
            }
            val dishTypes = repository.observeDishTypes().first()
            val allTechnologies = repository.observeCookingTechnologies().first()

            if (recipeId == 0L) {
                _uiState.value = RecipeEditorUiState(
                    ingredients = ingredients,
                    dishTypes = dishTypes,
                    allTechnologies = allTechnologies,
                    allowedTechnologies = allTechnologies,
                    composition = listOf(newRow()),
                    steps = listOf(newStepRow()),
                    status = RecipeEditorStatus.NEW
                )
                return@launch
            }

            val recipe = repository.getRecipeById(recipeId)
            if (recipe == null) {
                _uiState.value = RecipeEditorUiState(
                    ingredients = ingredients,
                    dishTypes = dishTypes,
                    allTechnologies = allTechnologies,
                    status = RecipeEditorStatus.MISSING
                )
                return@launch
            }

            val rows = repository.getRecipeComposition(recipeId).map { component ->
                newRow(
                    ingredientId = component.idIngredient,
                    amount = formatAmount(component.amountPerUnit)
                )
            }
            val stepRows = repository.getRecipeSteps(recipeId).map { step ->
                newStepRow(text = step.text)
            }

            val allowedTechnologies = technologiesFor(recipe.category, allTechnologies)
            _uiState.value = RecipeEditorUiState(
                attributes = RecipeAttributes(
                    dishName = recipe.dishName,
                    description = recipe.description,
                    category = recipe.category,
                    cookingTechnology = resolveTechnology(
                        allowedTechnologies,
                        recipe.cookingTechnology
                    ),
                    isReadyMade = recipe.isReadyMade,
                    priceKopecks = recipe.priceKopecks,
                    imagePath = recipe.imagePath
                ),
                priceText = recipe.priceKopecks?.let {
                    BigDecimal.valueOf(it, 2).toPlainString().replace('.', ',')
                } ?: "",
                ingredients = ingredients,
                dishTypes = dishTypes,
                allTechnologies = allTechnologies,
                allowedTechnologies = allowedTechnologies,
                composition = if (rows.isEmpty()) listOf(newRow()) else rows,
                steps = if (stepRows.isEmpty()) listOf(newStepRow()) else stepRows,
                status = RecipeEditorStatus.READY
            )
        }
    }

    fun addStepRow() {
        update { state ->
            if (state.steps.size >= MAX_RECIPE_STEPS) {
                state
            } else {
                state.copy(steps = state.steps + newStepRow(), error = null)
            }
        }
    }

    fun removeStepRow(rowId: Long) {
        update { state ->
            if (state.steps.size <= 1) {
                state
            } else {
                state.copy(
                    steps = state.steps.filterNot { row -> row.rowId == rowId },
                    error = null
                )
            }
        }
    }

    fun setStepText(rowId: Long, text: String) {
        update { state ->
            state.copy(
                steps = state.steps.map { row ->
                    if (row.rowId == rowId) {
                        row.copy(text = text.take(MAX_DESCRIPTION_LENGTH))
                    } else {
                        row
                    }
                },
                error = null
            )
        }
    }

    fun moveStepUp(rowId: Long) {
        update { state ->
            val index = state.steps.indexOfFirst { it.rowId == rowId }
            if (index <= 0) {
                state
            } else {
                val steps = state.steps.toMutableList()
                val temp = steps[index - 1]
                steps[index - 1] = steps[index]
                steps[index] = temp
                state.copy(steps = steps.toList(), error = null)
            }
        }
    }

    fun moveStepDown(rowId: Long) {
        update { state ->
            val index = state.steps.indexOfFirst { it.rowId == rowId }
            if (index < 0 || index >= state.steps.size - 1) {
                state
            } else {
                val steps = state.steps.toMutableList()
                val temp = steps[index + 1]
                steps[index + 1] = steps[index]
                steps[index] = temp
                state.copy(steps = steps.toList(), error = null)
            }
        }
    }



    fun setPriceText(value: String) {
        update {
            it.copy(
                priceText = value.take(MAX_PRICE_TEXT_LENGTH),
                priceError = null
            )
        }
    }

    fun setDishName(value: String) {
        updateAttributes { it.copy(dishName = value.take(MAX_NAME_LENGTH)) }
    }

    fun setDescription(value: String) {
        updateAttributes { it.copy(description = value.take(MAX_DESCRIPTION_LENGTH)) }
    }

    fun setImagePath(name: String) {
        updateAttributes { it.copy(imagePath = name) }
    }

    fun clearImagePath() {
        updateAttributes { it.copy(imagePath = null) }
    }

    fun setCategory(value: String) {
        val category = value.take(MAX_TEXT_LENGTH)
        updateAttributes { it.copy(category = category) }
        reloadAllowedTechnologies(category)
    }

    private fun reloadAllowedTechnologies(category: String) {
        viewModelScope.launch {
            val technologies = technologiesFor(category, _uiState.value.allTechnologies)
            update { state ->
                state.copy(
                    allowedTechnologies = technologies,
                    attributes = state.attributes.copy(
                        cookingTechnology = resolveTechnology(
                            technologies,
                            state.attributes.cookingTechnology
                        )
                    ),
                    error = null
                )
            }
        }
    }

    private fun resolveTechnology(technologies: List<String>, current: String): String {
        return when {
            technologies.isEmpty() -> ""
            technologies.size == 1 -> technologies.first()
            current in technologies -> current
            else -> ""
        }
    }

    private suspend fun technologiesFor(
        category: String,
        allTechnologies: List<String>
    ): List<String> {
        return if (category.isBlank()) {
            allTechnologies
        } else {
            repository.technologiesForDishType(category)
        }
    }

    fun setCookingTechnology(value: String) {
        updateAttributes { it.copy(cookingTechnology = value.take(MAX_TEXT_LENGTH)) }
    }

    fun setReadyMade(value: Boolean) {
        updateAttributes { it.copy(isReadyMade = value) }
    }

    fun addCompositionRow() {
        update { it.copy(composition = it.composition + newRow(), error = null) }
    }

    fun removeCompositionRow(rowId: Long) {
        update { state ->
            if (state.composition.size <= 1) {
                state
            } else {
                state.copy(
                    composition = state.composition.filterNot { row -> row.rowId == rowId },
                    error = null
                )
            }
        }
    }

    fun setRowIngredient(rowId: Long, ingredientId: Long) {
        update { state ->
            state.copy(
                composition = state.composition.map { row ->
                    if (row.rowId == rowId) row.copy(ingredientId = ingredientId) else row
                },
                error = null
            )
        }
    }

    fun setRowAmount(rowId: Long, raw: String) {
        val amount = sanitizeAmount(raw)
        update { state ->
            state.copy(
                composition = state.composition.map { row ->
                    if (row.rowId == rowId) row.copy(amount = amount) else row
                },
                error = null
            )
        }
    }

    fun save(onSaved: () -> Unit) {
        val current = _uiState.value
        if (current.isSaving) {
            return
        }
        val price = parseRecipePrice(current.priceText)
        if (price is RecipePriceInput.Invalid) {
            update { it.copy(priceError = price.message) }
            return
        }
        val priceKopecks = (price as RecipePriceInput.Valid).kopecks
        val state = current.copy(
            attributes = current.attributes.copy(priceKopecks = priceKopecks)
        )

        update { it.copy(isSaving = true, error = null, priceError = null) }
        viewModelScope.launch {
            val draft = state.toDraft(recipeId)
            try {
                when (val result = saveRecipeUseCase.execute(draft)) {
                    is SaveRecipeResult.Saved -> {
                        update { it.copy(isSaving = false) }
                        onSaved()
                    }
                    is SaveRecipeResult.Invalid -> {
                        update {
                            it.copy(
                                isSaving = false,
                                error = RecipeEditorError.Invalid(result.reason)
                            )
                        }
                    }
                    SaveRecipeResult.NotFound -> {
                        update {
                            it.copy(
                                isSaving = false,
                                status = RecipeEditorStatus.MISSING
                            )
                        }
                    }
                }
            } catch (e: SQLException) {
                update {
                    it.copy(
                        isSaving = false,
                        error = RecipeEditorError.Storage(
                            e.message ?: "Не удалось сохранить рецепт"
                        )
                    )
                }
            }
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val state = _uiState.value
        if (state.isSaving || state.status != RecipeEditorStatus.READY) {
            return
        }
        update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                if (deleteRecipeUseCase.execute(recipeId)) {
                    update { it.copy(isSaving = false) }
                    onDeleted()
                } else {
                    update {
                        it.copy(
                            isSaving = false,
                            status = RecipeEditorStatus.MISSING
                        )
                    }
                }
            } catch (e: SQLException) {
                update {
                    it.copy(
                        isSaving = false,
                        error = RecipeEditorError.Storage(
                            e.message ?: "Не удалось удалить рецепт"
                        )
                    )
                }
            }
        }
    }

    private fun update(transform: (RecipeEditorUiState) -> RecipeEditorUiState) {
        _uiState.value = transform(_uiState.value)
    }

    private fun updateAttributes(transform: (RecipeAttributes) -> RecipeAttributes) {
        update { it.copy(attributes = transform(it.attributes), error = null) }
    }

    private fun newRow(ingredientId: Long? = null, amount: String = ""): CompositionRow {
        val row = CompositionRow(rowId = nextRowId, ingredientId = ingredientId, amount = amount)
        nextRowId += 1
        return row
    }

    private fun newStepRow(text: String = ""): StepRow {
        val row = StepRow(rowId = nextRowId, text = text)
        nextRowId += 1
        return row
    }

    private fun sanitizeAmount(raw: String): String {
        val filtered = raw
            .filter { it.isDigit() || it == '.' || it == ',' }
            .replace(',', '.')
        val dotIndex = filtered.indexOf('.')
        if (dotIndex < 0) {
            return filtered.take(MAX_AMOUNT_LENGTH)
        }
        val whole = filtered.substring(0, dotIndex).take(MAX_AMOUNT_LENGTH)
        val fraction = filtered.substring(dotIndex + 1)
            .filter { it.isDigit() }
            .take(MAX_FRACTION_LENGTH)
        return if (fraction.isEmpty()) "$whole." else "$whole.$fraction"
    }
}


private fun formatAmount(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}

private fun RecipeEditorUiState.toDraft(recipeId: Long): RecipeDraft {
    val draftComposition = composition.mapNotNull { row ->
        val ingredientId = row.ingredientId ?: return@mapNotNull null
        RecipeCompositionDraft(
            ingredientId = ingredientId,
            amountPerUnit = row.amount.toDoubleOrNull() ?: 0.0
        )
    }
    val draftSteps = steps
        .map { RecipeStepDraft(text = it.text.trim()) }
        .filter { it.text.isNotEmpty() }
    return RecipeDraft(
        id = if (status == RecipeEditorStatus.NEW) 0L else recipeId,
        attributes = attributes,
        composition = draftComposition,
        steps = draftSteps
    )
}

class RecipeEditorViewModelFactory(
    private val recipeId: Long,
    private val repository: WarehouseRepository,
    private val saveRecipeUseCase: SaveRecipeUseCase,
    private val deleteRecipeUseCase: DeleteRecipeUseCase
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RecipeEditorViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return RecipeEditorViewModel(
                recipeId,
                repository,
                saveRecipeUseCase,
                deleteRecipeUseCase
            ) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}