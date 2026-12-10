package com.kitchino.app.warehouse.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.Flow

private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5000L

data class RecipeIngredientDisplay(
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
    val steps: List<String> = emptyList()
)

data class RecipeFilter(
    val dishTypes: Set<String> = emptySet(),
    val cookingTechnologies: Set<String> = emptySet(),
    val ingredientCategories: Set<String> = emptySet(),
    val ingredientSubcategories: Set<String> = emptySet()
) {
    fun isEmpty(): Boolean {
        return dishTypes.isEmpty() && cookingTechnologies.isEmpty() &&
                ingredientCategories.isEmpty() && ingredientSubcategories.isEmpty()
    }
}

private data class FilterOptions(
    val dishTypes: List<String>,
    val technologies: List<String>,
    val categories: List<String>,
    val subcategories: List<String>
)

data class RecipesUiState(
    val isLoading: Boolean = true,
    val recipes: List<RecipeWithComposition> = emptyList(),
    val filteredRecipes: List<RecipeWithComposition> = emptyList(),
    val currentFilter: RecipeFilter = RecipeFilter(),
    val availableDishTypes: List<String> = emptyList(),
    val availableCookingTechnologies: List<String> = emptyList(),
    val availableIngredientCategories: List<String> = emptyList(),
    val availableIngredientSubcategories: List<String> = emptyList()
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
                    steps = steps
                )
            }
        }

    private val filterOptions: Flow<FilterOptions> = combine(
        repository.observeDishTypes(),
        repository.observeCookingTechnologies(),
        repository.observeIngredientCategories(),
        repository.observeIngredientSubcategories()
    ) { dishTypes, technologies, categories, subcategories ->
        FilterOptions(dishTypes, technologies, categories, subcategories)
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
            val matchesCat = filter.ingredientCategories.isEmpty() ||
                    filter.ingredientCategories.all { cat ->
                        recipe.ingredients.any { it.category == cat }
                    }
            val matchesSub = filter.ingredientSubcategories.isEmpty() ||
                    filter.ingredientSubcategories.all { sub ->
                        recipe.ingredients.any { it.subcategory == sub }
                    }
            matchesType && matchesTech && matchesCat && matchesSub
        }

        RecipesUiState(
            isLoading = false,
            recipes = allRecipes,
            filteredRecipes = filtered,
            currentFilter = filter,
            availableDishTypes = options.dishTypes,
            availableCookingTechnologies = options.technologies,
            availableIngredientCategories = options.categories,
            availableIngredientSubcategories = options.subcategories
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = RecipesUiState()
    )

    fun applyFilter(filter: RecipeFilter) {
        _filter.value = filter
    }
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