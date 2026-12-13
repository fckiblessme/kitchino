package com.kitchino.app.warehouse.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val SHORT_LABEL_LENGTH = 12
private const val DIALOG_CONTENT_HEIGHT = 480

@Composable
fun RecipeFilterDialog(
    uiState: RecipesUiState,
    onApply: (RecipeFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDishTypes by remember { mutableStateOf(uiState.currentFilter.dishTypes) }
    var selectedTechnologies by remember { mutableStateOf(uiState.currentFilter.cookingTechnologies) }
    var ingredientFilters by remember { mutableStateOf(uiState.currentFilter.ingredientFilters) }
    var expandedCategories by remember { mutableStateOf(uiState.currentFilter.ingredientFilters.keys) }
    var expandedSubcategories by remember { mutableStateOf(emptySet<Pair<String, String>>()) }
    var dishTypesExpanded by remember { mutableStateOf(false) }
    var technologiesExpanded by remember { mutableStateOf(false) }
    var ingredientsExpanded by remember { mutableStateOf(false) }

    val availability = remember(uiState.recipes, selectedDishTypes, selectedTechnologies, ingredientFilters) {
        computeAvailability(uiState, selectedDishTypes, selectedTechnologies, ingredientFilters)
    }

    val toggleDishType: (String) -> Unit = { option ->
        selectedDishTypes = toggle(selectedDishTypes, option)
    }
    val toggleTechnology: (String) -> Unit = { option ->
        selectedTechnologies = toggle(selectedTechnologies, option)
    }
    val toggleCategory: (String) -> Unit = { category ->
        ingredientFilters = if (ingredientFilters.containsKey(category)) {
            ingredientFilters - category
        } else {
            ingredientFilters + (category to CategoryFilter.WholeCategory(category))
        }
    }
    val toggleSubcategory: (String, String) -> Unit = { category, subcategory ->
        val selectedNow = (ingredientFilters[category] as? CategoryFilter.Subcategories)
            ?.subcategories
            .orEmpty()
        val next = if (subcategory in selectedNow) selectedNow - subcategory else selectedNow + subcategory
        ingredientFilters = if (next.isEmpty()) {
            ingredientFilters - category
        } else {
            ingredientFilters + (category to CategoryFilter.Subcategories(category, next))
        }
    }
    val toggleIngredient: (String, Long) -> Unit = { category, ingredientId ->
        val selectedNow = (ingredientFilters[category] as? CategoryFilter.Ingredients)
            ?.ingredientIds
            .orEmpty()
        val next = if (ingredientId in selectedNow) {
            selectedNow - ingredientId
        } else {
            selectedNow + ingredientId
        }
        ingredientFilters = if (next.isEmpty()) {
            ingredientFilters - category
        } else {
            ingredientFilters + (category to CategoryFilter.Ingredients(category, next))
        }
    }
    val toggleCategoryExpanded: (String) -> Unit = { category ->
        expandedCategories = if (category in expandedCategories) {
            expandedCategories - category
        } else {
            expandedCategories + category
        }
    }
    val toggleSubcategoryExpanded: (String, String) -> Unit = { category, subcategory ->
        val key = category to subcategory
        expandedSubcategories = if (key in expandedSubcategories) {
            expandedSubcategories - key
        } else {
            expandedSubcategories + key
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                "Фильтрация рецептов",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DIALOG_CONTENT_HEIGHT.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    CollapsibleSection(
                        title = "Вид блюда",
                        selectedCount = selectedDishTypes.size,
                        isExpanded = dishTypesExpanded,
                        onToggleExpanded = { dishTypesExpanded = !dishTypesExpanded }
                    ) {
                        ChipColumn(
                            options = uiState.availableDishTypes,
                            selected = selectedDishTypes,
                            isEnabled = { option -> option in availability.dishTypes },
                            onToggle = toggleDishType
                        )
                    }
                }
                item {
                    CollapsibleSection(
                        title = "Технология приготовления",
                        selectedCount = selectedTechnologies.size,
                        isExpanded = technologiesExpanded,
                        onToggleExpanded = { technologiesExpanded = !technologiesExpanded }
                    ) {
                        ChipColumn(
                            options = uiState.availableCookingTechnologies,
                            selected = selectedTechnologies,
                            isEnabled = { option -> option in availability.technologies },
                            onToggle = toggleTechnology
                        )
                    }
                }
                item {
                    SectionHeader(
                        title = "Ингредиенты",
                        selectedCount = ingredientSelectionCount(ingredientFilters),
                        isExpanded = ingredientsExpanded,
                        onToggleExpanded = { ingredientsExpanded = !ingredientsExpanded }
                    )
                }
                if (ingredientsExpanded) {
                    items(uiState.ingredientTree, key = { it.name }) { node ->
                        CategoryBlock(
                            state = categoryBlockState(
                                node = node,
                                filter = ingredientFilters[node.name],
                                expandedCategories = expandedCategories,
                                expandedSubcategories = expandedSubcategories,
                                availability = availability
                            ),
                            actions = CategoryBlockActions(
                                onToggleCategory = { toggleCategory(node.name) },
                                onToggleSubcategory = { subcategory ->
                                    toggleSubcategory(node.name, subcategory)
                                },
                                onToggleIngredient = { ingredientId ->
                                    toggleIngredient(node.name, ingredientId)
                                },
                                onToggleExpanded = { toggleCategoryExpanded(node.name) },
                                onToggleSubcategoryExpanded = { subcategory ->
                                    toggleSubcategoryExpanded(node.name, subcategory)
                                }
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        RecipeFilter(
                            dishTypes = selectedDishTypes,
                            cookingTechnologies = selectedTechnologies,
                            ingredientFilters = ingredientFilters
                        )
                    )
                }
            ) {
                Text("Применить", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onApply(RecipeFilter()) }) {
                    Text("Сбросить", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Отмена", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    )
}

private data class FilterAvailability(
    val dishTypes: Set<String>,
    val technologies: Set<String>,
    val categories: Set<String>,
    val subcategories: Set<Pair<String, String>>,
    val ingredients: Set<Long>
)

private data class CategoryBlockState(
    val node: IngredientCategoryNode,
    val filter: CategoryFilter?,
    val isExpanded: Boolean,
    val expandedSubcategory: String?,
    val isCategoryEnabled: Boolean,
    val enabledSubcategories: Set<String>,
    val enabledIngredients: Set<Long>
)

private data class SubcategoryRowState(
    val node: IngredientSubcategoryNode,
    val filter: CategoryFilter?,
    val isExpanded: Boolean,
    val enabledIngredients: Set<Long>
)

@Composable
private fun CollapsibleSection(
    title: String,
    selectedCount: Int,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            selectedCount = selectedCount,
            isExpanded = isExpanded,
            onToggleExpanded = onToggleExpanded
        )
        if (isExpanded) content()
    }
}

@Composable
private fun SectionHeader(
    title: String,
    selectedCount: Int,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = sectionTitle(title, selectedCount),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(top = 8.dp, bottom = 4.dp)
        )
        IconButton(onClick = onToggleExpanded) {
            Icon(
                imageVector = if (isExpanded) {
                    Icons.Filled.KeyboardArrowUp
                } else {
                    Icons.Filled.KeyboardArrowDown
                },
                contentDescription = if (isExpanded) "Свернуть раздел" else "Развернуть раздел",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class CategoryBlockActions(
    val onToggleCategory: () -> Unit,
    val onToggleSubcategory: (String) -> Unit,
    val onToggleIngredient: (Long) -> Unit,
    val onToggleExpanded: () -> Unit,
    val onToggleSubcategoryExpanded: (String) -> Unit
)

@Composable
private fun CategoryBlock(
    state: CategoryBlockState,
    actions: CategoryBlockActions
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val isWholeSelected = state.filter is CategoryFilter.WholeCategory
            FilterChip(
                selected = isWholeSelected,
                onClick = actions.onToggleCategory,
                enabled = isWholeSelected || state.isCategoryEnabled,
                label = { Text(categoryLabel(state), fontSize = labelFontSize(state.node.name)) },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
            if (state.node.subcategories.isNotEmpty()) {
                IconButton(onClick = actions.onToggleExpanded) {
                    Icon(
                        imageVector = if (state.isExpanded) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = if (state.isExpanded) {
                            "Свернуть подкатегории"
                        } else {
                            "Показать подкатегории"
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (state.isExpanded && state.node.subcategories.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.node.subcategories.forEach { subcategory ->
                    SubcategoryRow(
                        state = SubcategoryRowState(
                            node = subcategory,
                            filter = state.filter,
                            isExpanded = state.expandedSubcategory == subcategory.name,
                            enabledIngredients = state.enabledIngredients
                        ),
                        isEnabled = subcategory.name in state.enabledSubcategories,
                        onToggle = { actions.onToggleSubcategory(subcategory.name) },
                        onToggleExpanded = { actions.onToggleSubcategoryExpanded(subcategory.name) },
                        onToggleIngredient = actions.onToggleIngredient
                    )
                }
            }
        }
    }
}

@Composable
private fun SubcategoryRow(
    state: SubcategoryRowState,
    isEnabled: Boolean,
    onToggle: () -> Unit,
    onToggleExpanded: () -> Unit,
    onToggleIngredient: (Long) -> Unit
) {
    val selectedSubcategories = (state.filter as? CategoryFilter.Subcategories)
        ?.subcategories
        .orEmpty()
    val isSelected = state.node.name in selectedSubcategories

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = isSelected,
                onClick = onToggle,
                enabled = isSelected || isEnabled,
                label = { Text(state.node.name, fontSize = labelFontSize(state.node.name)) },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
            if (state.node.ingredients.isNotEmpty()) {
                IconButton(onClick = onToggleExpanded) {
                    Icon(
                        imageVector = if (state.isExpanded) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = if (state.isExpanded) {
                            "Свернуть ингредиенты"
                        } else {
                            "Показать ингредиенты"
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (state.isExpanded && state.node.ingredients.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val selectedIngredients = (state.filter as? CategoryFilter.Ingredients)
                    ?.ingredientIds
                    .orEmpty()
                state.node.ingredients.forEach { ingredient ->
                    val isChosen = ingredient.id in selectedIngredients
                    FilterChip(
                        selected = isChosen,
                        onClick = { onToggleIngredient(ingredient.id) },
                        enabled = isChosen || ingredient.id in state.enabledIngredients,
                        label = { Text(ingredient.name, fontSize = labelFontSize(ingredient.name)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ChipColumn(
    options: List<String>,
    selected: Set<String>,
    isEnabled: (String) -> Boolean,
    onToggle: (String) -> Unit
) {
    if (options.isEmpty()) {
        Text("Нет вариантов", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { option ->
            val isSelected = option in selected
            FilterChip(
                selected = isSelected,
                onClick = { onToggle(option) },
                enabled = isSelected || isEnabled(option),
                label = { Text(option, fontSize = labelFontSize(option)) },
                modifier = Modifier.fillMaxWidth(),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
        }
    }
}

private fun categoryBlockState(
    node: IngredientCategoryNode,
    filter: CategoryFilter?,
    expandedCategories: Set<String>,
    expandedSubcategories: Set<Pair<String, String>>,
    availability: FilterAvailability
): CategoryBlockState {
    return CategoryBlockState(
        node = node,
        filter = filter,
        isExpanded = node.name in expandedCategories,
        expandedSubcategory = expandedSubcategories
            .firstOrNull { it.first == node.name }
            ?.second,
        isCategoryEnabled = node.name in availability.categories,
        enabledSubcategories = node.subcategories
            .map { it.name }
            .filter { subcategory -> (node.name to subcategory) in availability.subcategories }
            .toSet(),
        enabledIngredients = availability.ingredients
    )
}

private fun computeAvailability(
    uiState: RecipesUiState,
    dishTypes: Set<String>,
    technologies: Set<String>,
    ingredientFilters: Map<String, CategoryFilter>
): FilterAvailability {
    if (uiState.recipes.isEmpty()) {
        return FilterAvailability(
            dishTypes = uiState.availableDishTypes.toSet(),
            technologies = uiState.availableCookingTechnologies.toSet(),
            categories = uiState.ingredientTree.map { it.name }.toSet(),
            subcategories = uiState.ingredientTree
                .flatMap { node -> node.subcategories.map { subcategory -> node.name to subcategory.name } }
                .toSet(),
            ingredients = uiState.ingredientTree
                .flatMap { node ->
                    node.subcategories.flatMap { subcategory -> subcategory.ingredients.map { it.id } }
                }
                .toSet()
        )
    }
    val dishTypeOptions = HashSet<String>()
    val technologyOptions = HashSet<String>()
    val categories = HashSet<String>()
    val subcategories = HashSet<Pair<String, String>>()
    val allowedIngredients = HashSet<Long>()
    for (recipe in uiState.recipes) {
        val matchesTypes = dishTypes.isEmpty() || recipe.category in dishTypes
        val matchesTechnologies = technologies.isEmpty() || recipe.cookingTechnology in technologies
        val matchesIngredients = matchesIngredientsExcept(recipe, ingredientFilters, null)
        if (matchesTechnologies && matchesIngredients) {
            dishTypeOptions += recipe.category
        }
        if (matchesTypes && matchesIngredients) {
            technologyOptions += recipe.cookingTechnology
        }
        if (!matchesTypes || !matchesTechnologies) continue
        for (ingredient in recipe.ingredients) {
            if (ingredient.category.isEmpty()) continue
            if (!matchesIngredientsExcept(recipe, ingredientFilters, ingredient.category)) continue
            categories += ingredient.category
            if (ingredient.subcategory.isNotEmpty()) {
                subcategories += ingredient.category to ingredient.subcategory
            }
            allowedIngredients += ingredient.ingredientId
        }
    }
    return FilterAvailability(
        dishTypes = dishTypeOptions,
        technologies = technologyOptions,
        categories = categories,
        subcategories = subcategories,
        ingredients = allowedIngredients
    )
}

private fun matchesIngredientsExcept(
    recipe: RecipeWithComposition,
    ingredientFilters: Map<String, CategoryFilter>,
    ignoredCategory: String?
): Boolean {
    return ingredientFilters.values.all { filter ->
        filter.category == ignoredCategory || filter.matches(recipe.ingredients)
    }
}

private fun labelFontSize(label: String) = if (label.length <= SHORT_LABEL_LENGTH) 14.sp else 12.sp

private fun categoryLabel(state: CategoryBlockState): String {
    val count = when (val filter = state.filter) {
        null -> 0
        is CategoryFilter.WholeCategory -> 0
        is CategoryFilter.Subcategories -> filter.subcategories.size
        is CategoryFilter.Ingredients -> filter.ingredientIds.size
    }
    return if (count == 0) state.node.name else "${state.node.name} · $count"
}

private fun ingredientSelectionCount(filters: Map<String, CategoryFilter>): Int {
    return filters.values.sumOf { filter ->
        when (filter) {
            is CategoryFilter.WholeCategory -> 1
            is CategoryFilter.Subcategories -> filter.subcategories.size
            is CategoryFilter.Ingredients -> filter.ingredientIds.size
        }
    }
}

private fun sectionTitle(title: String, selectedCount: Int): String =
    if (selectedCount == 0) title else "$title · $selectedCount"

private fun toggle(selected: Set<String>, option: String): Set<String> =
    if (option in selected) selected - option else selected + option