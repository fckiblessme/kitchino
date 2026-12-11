package com.kitchino.app.warehouse.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RecipeFilterDialog(
    currentFilter: RecipeFilter,
    dishTypes: List<String>,
    cookingTechnologies: List<String>,
    ingredientCategories: List<String>,
    ingredientSubcategories: List<String>,
    onApply: (RecipeFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDishTypes by remember { mutableStateOf(currentFilter.dishTypes) }
    var selectedTechnologies by remember { mutableStateOf(currentFilter.cookingTechnologies) }
    var selectedCategories by remember { mutableStateOf(currentFilter.ingredientCategories) }
    var selectedSubcategories by remember { mutableStateOf(currentFilter.ingredientSubcategories) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text("Фильтрация рецептов", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chipSection("Вид блюда", dishTypes, selectedDishTypes) { selectedDishTypes = it }
                chipSection("Технология приготовления", cookingTechnologies, selectedTechnologies) {
                    selectedTechnologies = it
                }
                chipSection("Категория ингредиента", ingredientCategories, selectedCategories) {
                    selectedCategories = it
                }
                chipSection("Подкатегория ингредиента", ingredientSubcategories, selectedSubcategories) {
                    selectedSubcategories = it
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
                            ingredientCategories = selectedCategories,
                            ingredientSubcategories = selectedSubcategories
                        )
                    )
                }
            ) {
                Text("Применить", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onApply(RecipeFilter()) }
                ) {
                    Text("Сбросить", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Отмена", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    )
}

private fun LazyGridScope.chipSection(
    title: String,
    options: List<String>,
    selected: Set<String>,
    onChange: (Set<String>) -> Unit
) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
    if (options.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Нет вариантов", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    items(options) { option ->
        FilterChip(
            selected = option in selected,
            onClick = {
                onChange(if (option in selected) selected - option else selected + option)
            },
            label = {
                Text(
                    text = option,
                    fontSize = if (option.length <= 12) 14.sp else 12.sp
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        )
    }
}
