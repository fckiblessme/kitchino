package com.kitchino.app.warehouse.ui.ingredients

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.warehouse.domain.IngredientDeleteResult
import com.kitchino.app.warehouse.domain.IngredientForecast
import com.kitchino.app.warehouse.domain.MAX_INGREDIENT_NAME_LENGTH
import com.kitchino.app.warehouse.domain.formatQuantity
import com.kitchino.app.warehouse.domain.maxStockFor
import com.kitchino.app.warehouse.ui.components.CategoryFilterNode
import com.kitchino.app.warehouse.ui.components.IngredientCategoryFilterDialog
import com.kitchino.app.warehouse.ui.components.IngredientCategorySelection
import com.kitchino.app.warehouse.ui.components.IngredientFilterButton
import com.kitchino.app.warehouse.ui.components.IngredientFilterDialogState

private val FALLBACK_UNITS = listOf("г", "мл", "шт")
private const val MAX_SUPPLY_AMOUNT_LENGTH = 10

private enum class AddIngredientField {
    UNIT,
    CATEGORY,
    SUBCATEGORY
}

@Composable
fun IngredientsScreen(
    uiState: IngredientsUiState,
    viewModel: IngredientsViewModel
) {
    val supplyState by viewModel.supplyState.collectAsState()
    val context = LocalContext.current
    var ingredientToSupply by remember { mutableStateOf<IngredientForecast?>(null) }
    var selection by remember { mutableStateOf(IngredientCategorySelection()) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var ingredientToDelete by remember { mutableStateOf<IngredientForecast?>(null) }
    var isDeletingIngredient by remember { mutableStateOf(false) }
    var deleteIngredientError by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    val addError = remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        addError.value = null
                        showAddDialog = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Новый ингредиент",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IngredientFilterButton(
                    isActive = !selection.isEmpty(),
                    onClick = { showFilterDialog = true }
                )
            }

            val visibleForecasts = uiState.forecasts.filter { forecast ->
                val categoryRef = uiState.categories[forecast.ingredientId]
                selection.matches(
                    categoryRef?.category.orEmpty(),
                    categoryRef?.subcategory.orEmpty()
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                uiState.forecasts.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("На складе пока ничего нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                visibleForecasts.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(visibleForecasts) { forecast ->
                            IngredientCard(
                                forecast = forecast,
                                onSupplyClick = { ingredientToSupply = forecast },
                                onDeleteClick = {
                                    deleteIngredientError = null
                                    ingredientToDelete = forecast
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterDialog) {
        IngredientCategoryFilterDialog(
            state = IngredientFilterDialogState(
                title = "Фильтрация склада",
                tree = uiState.ingredientTree,
                selection = selection,
                enabledCategories = uiState.forecasts
                    .mapNotNull { uiState.categories[it.ingredientId] }
                    .map { it.category }
                    .toSet(),
                enabledSubcategories = uiState.forecasts
                    .mapNotNull { uiState.categories[it.ingredientId] }
                    .map { it.category to it.subcategory }
                    .toSet()
            ),
            onApply = { result ->
                selection = result.selection
                showFilterDialog = false
            },
            onDismiss = { showFilterDialog = false }
        )
    }

    if (showAddDialog) {
        AddIngredientDialog(
            unitsByCategory = uiState.unitsByCategory,
            categories = uiState.ingredientTree,
            errorState = addError,
            onDismiss = {
                showAddDialog = false
                addError.value = null
            },
            onConfirm = { name, unit, category, subcategory, leadTimeDays ->
                viewModel.addIngredient(
                    draft = IngredientDraft(name, unit, category, subcategory, leadTimeDays),
                    onComplete = { success, message ->
                        if (success) {
                            Toast.makeText(context, "Ингредиент добавлен", Toast.LENGTH_SHORT).show()
                            addError.value = null
                            showAddDialog = false
                        } else {
                            addError.value = message ?: "Не удалось добавить ингредиент"
                        }
                    }
                )
            }
        )
    }

    ingredientToSupply?.let { forecast ->
        SupplyDialog(
            state = SupplyDialogState(
                forecast = forecast,
                shelfLifeDaysLimit = uiState.shelfLifeDaysFor(
                    uiState.categories[forecast.ingredientId]?.category.orEmpty()
                ),
                isSupplying = supplyState.isSupplying,
                errorMessage = supplyState.error
            ),
            onInputChange = { viewModel.clearSupplyError() },
            onDismiss = {
                ingredientToSupply = null
                viewModel.clearSupplyState()
            },
            onConfirm = { amount, days ->
                viewModel.supplyIngredient(
                    ingredientId = forecast.ingredientId,
                    amount = amount,
                    expirationDays = days,
                    onComplete = { success, message ->
                        if (success) {
                            Toast.makeText(context, "Запас пополнен", Toast.LENGTH_SHORT).show()
                            ingredientToSupply = null
                        } else {
                            Toast.makeText(context, message ?: "Ошибка", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        )
    }
    ingredientToDelete?.let { forecast ->
        DeleteIngredientDialog(
            state = DeleteIngredientDialogState(
                name = forecast.name,
                unit = forecast.unit,
                stock = forecast.currentStock,
                isDeleting = isDeletingIngredient,
                errorMessage = deleteIngredientError
            ),
            onDismiss = {
                ingredientToDelete = null
                deleteIngredientError = null
                isDeletingIngredient = false
            },
            onConfirm = {
                isDeletingIngredient = true
                deleteIngredientError = null
                viewModel.deleteIngredient(forecast.ingredientId) { result ->
                    isDeletingIngredient = false
                    if (result == IngredientDeleteResult.Deleted) {
                        Toast.makeText(context, ingredientDeleteMessage(result), Toast.LENGTH_SHORT).show()
                        ingredientToDelete = null
                    } else {
                        deleteIngredientError = ingredientDeleteMessage(result)
                    }
                }
            }
        )
    }
}


@Composable
private fun AddIngredientDialog(
    unitsByCategory: Map<String, List<String>>,
    categories: List<CategoryFilterNode>,
    errorState: MutableState<String?>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var subcategory by remember { mutableStateOf("") }
    var leadTimeText by remember { mutableStateOf("0") }
    var openField by remember { mutableStateOf<AddIngredientField?>(null) }
    val errorMessage = errorState.value

    val subcategoryOptions = categories
        .firstOrNull { it.name == category }
        ?.subcategories
        .orEmpty()
    val unitOptions = unitsByCategory[category]
        ?.takeIf { it.isNotEmpty() }
        ?: FALLBACK_UNITS

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Новый ингредиент",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { input ->
                        errorState.value = null
                        name = input.take(MAX_INGREDIENT_NAME_LENGTH)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Название") },
                    singleLine = true
                )
                PickerField(
                    label = "Категория",
                    value = category,
                    enabled = true,
                    onClick = { openField = AddIngredientField.CATEGORY }
                )
                PickerField(
                    label = "Подкатегория",
                    value = subcategory,
                    enabled = category.isNotBlank(),
                    onClick = { openField = AddIngredientField.SUBCATEGORY }
                )
                PickerField(
                    label = "Единица измерения",
                    value = unit,
                    enabled = category.isNotBlank(),
                    onClick = { openField = AddIngredientField.UNIT }
                )
                OutlinedTextField(
                    value = leadTimeText,
                    onValueChange = { input ->
                        errorState.value = null
                        leadTimeText = input.filter { it.isDigit() }.take(2)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Срок поставки, дней") },
                    enabled = category.isNotBlank(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text(
                    text = "Срок поставки: если запаса хватит меньше — «Пора заказывать»",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name,
                        unit,
                        category,
                        subcategory,
                        leadTimeText.toIntOrNull() ?: 0
                    )
                },
                enabled = name.isNotBlank() && unit.isNotBlank() && category.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
            }
        }
    )

    when (openField) {
        AddIngredientField.CATEGORY -> OptionPickerDialog(
            title = "Категория",
            options = categories.map { it.name },
            onSelect = { value ->
                errorState.value = null
                category = value
                subcategory = ""
                unit = ""
            },
            onDismiss = { openField = null }
        )
        AddIngredientField.SUBCATEGORY -> OptionPickerDialog(
            title = "Подкатегория",
            options = subcategoryOptions,
            onSelect = { value ->
                errorState.value = null
                subcategory = value
            },
            onDismiss = { openField = null }
        )
        AddIngredientField.UNIT -> OptionPickerDialog(
            title = "Единица измерения",
            options = unitOptions,
            onSelect = { value ->
                errorState.value = null
                unit = value
            },
            onDismiss = { openField = null }
        )
        null -> Unit
    }
}

@Composable
private fun PickerField(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(value.ifBlank { "Не выбрано" })
        }
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            if (options.isEmpty()) {
                Text(
                    text = "Нет доступных вариантов",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(options) { option ->
                        Text(
                            text = option,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(option)
                                    onDismiss()
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
            }
        }
    )
}

@Composable
private fun IngredientCard(
    forecast: IngredientForecast,
    onSupplyClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = forecast.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatQuantity(forecast.currentStock, forecast.unit),
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = onSupplyClick) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Пополнить",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Text(
                text = buildDaysUntilEmptyText(forecast.daysUntilEmpty),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = buildDaysUntilExpiryText(forecast.daysUntilExpiry),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = buildUsableDaysText(forecast.usableDays),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            if (forecast.shouldUseUrgently) {
                AlertBadge(
                    text = "Срочно использовать — скоро испортится",
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (forecast.shouldReorder) {
                AlertBadge(
                    text = "Пора заказывать",
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = DELETE_INGREDIENT_LABEL,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private data class SupplyDialogState(
    val forecast: IngredientForecast,
    val shelfLifeDaysLimit: Int,
    val isSupplying: Boolean,
    val errorMessage: String?
)

@Composable
private fun SupplyDialog(
    state: SupplyDialogState,
    onInputChange: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, expirationDays: Int) -> Unit
) {
    val forecast = state.forecast
    val shelfLifeDaysLimit = state.shelfLifeDaysLimit
    val isSupplying = state.isSupplying
    val errorMessage = state.errorMessage
    var amountText by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull() ?: 0.0
    val days = daysText.toIntOrNull() ?: 0
    val maxStock = maxStockFor(forecast.unit)
    val available = (maxStock - forecast.currentStock).coerceAtLeast(0.0)
    val overLimit = amount > available
    val overShelfLife = days > shelfLifeDaysLimit
    val inputInKilograms = forecast.unit.trim().lowercase() in listOf("г", "гр", "грамм")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Пополнить запас",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ингредиент: ${forecast.name}",
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Сейчас на складе: " +
                            formatQuantity(forecast.currentStock, forecast.unit),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (available > 0.0) {
                        "Предел запаса: ${formatQuantity(maxStock, forecast.unit)}. " +
                                "Можно добавить не более " +
                                formatQuantity(available, forecast.unit)
                    } else {
                        "Достигнут предел запаса — пополнять некуда"
                    },
                    fontSize = 13.sp,
                    color = if (overLimit || available <= 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        onInputChange()
                        amountText = input.filter { it.isDigit() || it == '.' || it == ',' }
                            .replace(',', '.')
                            .take(MAX_SUPPLY_AMOUNT_LENGTH)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Количество (${forecast.unit})")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = overLimit,
                    supportingText = {
                        if (inputInKilograms && amount > 0.0) {
                            Text("Это ${formatQuantity(amount, forecast.unit)}")
                        }
                    }
                )
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { input ->
                        onInputChange()
                        daysText = input.filter { it.isDigit() }.take(4)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Срок годности (дней)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = overShelfLife,
                    supportingText = {
                        Text("Не более $shelfLifeDaysLimit дней")
                    }
                )
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(amount, days) },
                enabled = !isSupplying && amount > 0 && days > 0 &&
                        !overLimit && !overShelfLife && available > 0.0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(if (isSupplying) "Пополняем..." else "Пополнить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
            }
        }
    )
}

@Composable
private fun AlertBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatDays(days: Double): String {
    return days.toInt().toString()
}

private fun buildDaysUntilEmptyText(daysUntilEmpty: Double?): String {
    if (daysUntilEmpty == null) {
        return "Расход по нулю — продукт не используется"
    }
    return "Хватит по расходу: ${formatDays(daysUntilEmpty)} дней"
}

private fun buildDaysUntilExpiryText(daysUntilExpiry: Double?): String {
    if (daysUntilExpiry == null) {
        return "Срок годности: партий с остатком нет"
    }
    if (daysUntilExpiry < 0.0) {
        return "Срок годности: ПРОСРОЧЕНО"
    }
    return "До истечения срока: ${formatDays(daysUntilExpiry)} дней"
}

private fun buildUsableDaysText(usableDays: Double?): String {
    if (usableDays == null) {
        return "Реальное использование: неизвестно"
    }
    return "Реальное использование: ${formatDays(usableDays)} дней"
}