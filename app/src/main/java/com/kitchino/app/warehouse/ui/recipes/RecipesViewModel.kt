package com.kitchino.app.warehouse.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.warehouse.data.entity.IngredientEntity
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.math.BigDecimal

private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5000L

data class RecipeIngredientDisplay(
    val ingredientId: Long,
    val name: String,
    val amountPerUnit: Double,
    val unit: String,
    val category: String,
    val subcategory: String
)

data class RecipeWithComposition(
    val recipeId: Long,
    val dishName: String,
    val description: String,
    val category: String,
    val cookingTechnology: String,
    val ingredients: List<RecipeIngredientDisplay>,
    val steps: List<String> = emptyList(),
    val priceKopecks: Long? = null,
    val imagePath: String? = null
)

data class IngredientRef(
    val id: Long,
    val name: String
)

data class IngredientSubcategoryNode(
    val name: String,
    val ingredients: List<IngredientRef>
)

data class IngredientCategoryNode(
    val name: String,
    val subcategories: List<IngredientSubcategoryNode>
)

sealed interface CategoryFilter {

    val category: String

    fun matches(ingredients: List<RecipeIngredientDisplay>): Boolean

    data class WholeCategory(override val category: String) : CategoryFilter {
        override fun matches(ingredients: List<RecipeIngredientDisplay>): Boolean {
            return ingredients.any { it.category == category }
        }
    }

    data class Subcategories(
        override val category: String,
        val subcategories: Set<String>
    ) : CategoryFilter {
        override fun matches(ingredients: List<RecipeIngredientDisplay>): Boolean {
            return ingredients.any { ingredient ->
                ingredient.category == category && ingredient.subcategory in subcategories
            }
        }
    }

    data class Ingredients(
        override val category: String,
        val ingredientIds: Set<Long>
    ) : CategoryFilter {
        override fun matches(ingredients: List<RecipeIngredientDisplay>): Boolean {
            return ingredients.any { it.ingredientId in ingredientIds }
        }
    }
}

data class RecipeFilter(
    val dishTypes: Set<String> = emptySet(),
    val cookingTechnologies: Set<String> = emptySet(),
    val ingredientFilters: Map<String, CategoryFilter> = emptyMap()
) {
    fun isEmpty(): Boolean {
        return dishTypes.isEmpty() && cookingTechnologies.isEmpty() && ingredientFilters.isEmpty()
    }

    fun matchesIngredients(ingredients: List<RecipeIngredientDisplay>): Boolean {
        return ingredientFilters.values.all { it.matches(ingredients) }
    }
}

private data class FilterOptions(
    val dishTypes: List<String>,
    val technologies: List<String>,
    val ingredientTree: List<IngredientCategoryNode>
)

data class RecipesUiState(
    val isLoading: Boolean = true,
    val recipes: List<RecipeWithComposition> = emptyList(),
    val filteredRecipes: List<RecipeWithComposition> = emptyList(),
    val currentFilter: RecipeFilter = RecipeFilter(),
    val availableDishTypes: List<String> = emptyList(),
    val availableCookingTechnologies: List<String> = emptyList(),
    val ingredientTree: List<IngredientCategoryNode> = emptyList()
)

class RecipesViewModel(
    private val repository: WarehouseRepository
) : ViewModel() {

    private val _filter = MutableStateFlow(RecipeFilter())

    private val recipes: Flow<List<RecipeWithComposition>> =
        repository.observeAllRecipes().map { recipes ->
            recipes.map { recipe ->
                val composition = repository.getRecipeComposition(recipe.idRecipe)
                val display = composition.mapNotNull { component ->
                    val ingredient = repository.getIngredientById(component.idIngredient)
                    if (ingredient == null) null
                    else RecipeIngredientDisplay(
                        ingredientId = ingredient.idIngredient,
                        name = ingredient.name,
                        amountPerUnit = component.amountPerUnit,
                        unit = ingredient.unit,
                        category = ingredient.category,
                        subcategory = ingredient.subcategory
                    )
                }
                val steps = repository.getRecipeSteps(recipe.idRecipe)
                    .sortedBy { it.stepNumber }
                    .map { it.text }
                RecipeWithComposition(
                    recipeId = recipe.idRecipe,
                    dishName = recipe.dishName,
                    description = recipe.description,
                    category = recipe.category,
                    cookingTechnology = recipe.cookingTechnology,
                    ingredients = display,
                    steps = steps,
                    priceKopecks = recipe.priceKopecks,
                    imagePath = recipe.imagePath
                )
            }
        }

    private val ingredientTree: Flow<List<IngredientCategoryNode>> =
        repository.observeAllIngredients().map(::buildTree)

    private val filterOptions: Flow<FilterOptions> = combine(
        repository.observeDishTypes(),
        repository.observeCookingTechnologies(),
        ingredientTree
    ) { dishTypes, technologies, tree ->
        FilterOptions(dishTypes, technologies, tree)
    }

    val uiState: StateFlow<RecipesUiState> = combine(
        recipes,
        filterOptions,
        _filter
    ) { allRecipes, options, filter ->
        val filtered = allRecipes.filter { recipe ->
            val matchesType = filter.dishTypes.isEmpty() ||
                    recipe.category in filter.dishTypes
            val matchesTech = filter.cookingTechnologies.isEmpty() ||
                    recipe.cookingTechnology in filter.cookingTechnologies
            matchesType && matchesTech && filter.matchesIngredients(recipe.ingredients)
        }

        RecipesUiState(
            isLoading = false,
            recipes = allRecipes,
            filteredRecipes = filtered,
            currentFilter = filter,
            availableDishTypes = options.dishTypes,
            availableCookingTechnologies = options.technologies,
            ingredientTree = options.ingredientTree
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = RecipesUiState()
    )

    private val _priceMessages = Channel<String>(Channel.BUFFERED)
    val priceMessages = _priceMessages.receiveAsFlow()

    fun saveRecipePrice(recipeId: Long, priceText: String) = viewModelScope.launch {
        val normalized = priceText.trim().replace(',', '.')
        if(!Regex("[0-9]+([.][0-9]{1,2})?").matches(normalized)){
            _priceMessages.send("Введите цену, например 250 или 250,50")
            return@launch
        }
        val kopecks: Long = try {
            BigDecimal(normalized).movePointRight(2).longValueExact()
        } catch (e: ArithmeticException) {
            _priceMessages.send("Слишком большая цена")
            return@launch
        }

        if (kopecks <= 0) {
            _priceMessages.send("Цена должна быть больше нуля")
            return@launch
        }
        try {
            repository.updateRecipePrice(recipeId, kopecks)
            _priceMessages.send("Цена сохранена")
        } catch (e: CancellationException){
            throw e
        } catch (e: android.database.SQLException) {
            _priceMessages.send("Не удалось сохранить цену")
        }
    }


    fun applyFilter(filter: RecipeFilter) {
        _filter.value = filter
    }
}

private fun buildTree(ingredients: List<IngredientEntity>): List<IngredientCategoryNode> {
    return ingredients
        .filter { it.category.isNotEmpty() }
        .groupBy { it.category }
        .map { (category, items) ->
            IngredientCategoryNode(
                name = category,
                subcategories = items
                    .filter { it.subcategory.isNotEmpty() }
                    .groupBy { it.subcategory }
                    .map { (subcategory, group) ->
                        IngredientSubcategoryNode(
                            name = subcategory,
                            ingredients = group
                                .map { IngredientRef(it.idIngredient, it.name) }
                                .sortedBy { it.name }
                        )
                    }
                    .sortedBy { it.name }
            )
        }
        .sortedBy { it.name }
}

class RecipesViewModelFactory(
    private val repository: WarehouseRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RecipesViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return RecipesViewModel(repository) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}