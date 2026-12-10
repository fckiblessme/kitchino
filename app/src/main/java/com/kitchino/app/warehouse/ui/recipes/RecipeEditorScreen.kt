package com.kitchino.app.warehouse.ui.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.ui.theme.StartScreenColor
import com.kitchino.app.warehouse.domain.RecipeValidationError
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward



@Composable
fun RecipeEditorScreen(
    uiState: RecipeEditorUiState,
    viewModel: RecipeEditorViewModel,
    onFinished: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (uiState.status) {
            RecipeEditorStatus.LOADING -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            RecipeEditorStatus.MISSING -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Рецепт не найден",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onFinished) {
                        Text("Вернуться к списку")
                    }
                }
            }
            RecipeEditorStatus.NEW, RecipeEditorStatus.READY -> {
                RecipeEditorForm(
                    uiState = uiState,
                    viewModel = viewModel,
                    onSaved = onFinished,
                    onDeleteClick = { confirmDelete = true }
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Удалить рецепт?",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Рецепт «${uiState.attributes.dishName}» и его состав будут " +
                            "удалены. Партии блюд и журнал списаний останутся.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        viewModel.delete(onDeleted = onFinished)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Отмена", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }
}

@Composable
private fun RecipeEditorForm(
    uiState: RecipeEditorUiState,
    viewModel: RecipeEditorViewModel,
    onSaved: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val invalidReason = (uiState.error as? RecipeEditorError.Invalid)?.reason

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (uiState.status == RecipeEditorStatus.NEW) {
                "Новый рецепт"
            } else {
                "Редактирование рецепта"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        OutlinedTextField(
            value = uiState.attributes.dishName,
            onValueChange = viewModel::setDishName,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Название блюда") },
            isError = invalidReason == RecipeValidationError.EMPTY_NAME,
            singleLine = true
        )

        OutlinedTextField(
            value = uiState.priceText,
            onValueChange = viewModel::setPriceText,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Цена за порцию, ₽") },
            placeholder = { Text("250,50") },
            singleLine = true,
            enabled = !uiState.isSaving,
            isError = uiState.priceError != null,
            supportingText = {
                Text(uiState.priceError ?: "Можно оставить пустым")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        OutlinedTextField(
            value = uiState.attributes.description,
            onValueChange = viewModel::setDescription,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Описание") },
            minLines = 2
        )

        ChoiceField(
            label = "Вид блюда",
            value = uiState.attributes.category,
            options = uiState.dishTypes,
            onSelect = viewModel::setCategory,
            readOnly = true
        )

        ChoiceField(
            label = "Технология приготовления",
            value = uiState.attributes.cookingTechnology,
            options = uiState.allowedTechnologies,
            onSelect = viewModel::setCookingTechnology,
            readOnly = true
        )
        if (uiState.attributes.category.isNotBlank() && uiState.allowedTechnologies.isEmpty()) {
            Text(
                text = "Для выбранного вида блюда нет разрешённых технологий. " +
                        "Выберите вид блюда из списка.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.tertiary
            )
        }


        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Готовое блюдо",
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Продаётся без приготовления на кухне",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = uiState.attributes.isReadyMade,
                onCheckedChange = viewModel::setReadyMade
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = "Состав на одну порцию",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        uiState.composition.forEach { row ->
            CompositionEditorRow(
                row = row,
                ingredients = uiState.ingredients,
                amountError = invalidReason == RecipeValidationError.NON_POSITIVE_AMOUNT &&
                        (row.amount.toDoubleOrNull() ?: 0.0) <= 0.0,
                callbacks = CompositionRowCallbacks(
                    onSelect = { ingredientId ->
                        viewModel.setRowIngredient(row.rowId, ingredientId)
                    },
                    onChange = { text -> viewModel.setRowAmount(row.rowId, text) },
                    onRemove = { viewModel.removeCompositionRow(row.rowId) }
                ),
                canRemove = uiState.composition.size > 1
            )
        }

        if (uiState.ingredients.isEmpty()) {
            Text(
                text = "На складе нет ингредиентов: сначала добавьте их на экране «Склад».",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        OutlinedButton(onClick = viewModel::addCompositionRow) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text("Добавить ингредиент")
        }
        Spacer(Modifier.height(4.dp))

        Text(
            text = "Шаги приготовления",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        uiState.steps.forEachIndexed { index, row ->
            StepEditorRow(
                row = row,
                stepNumber = index + 1,
                callbacks = StepRowCallbacks(
                    onTextChange = { text -> viewModel.setStepText(row.rowId, text) },
                    onMoveUp = { viewModel.moveStepUp(row.rowId) },
                    onMoveDown = { viewModel.moveStepDown(row.rowId) },
                    onRemove = { viewModel.removeStepRow(row.rowId) }
                ),
                canRemove = uiState.steps.size > 1,
                canMoveUp = index > 0,
                canMoveDown = index < uiState.steps.size - 1
            )
        }

        OutlinedButton(onClick = viewModel::addStepRow) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text("Добавить шаг")
        }

        val message = errorMessage(uiState.error)
        if (message != null) {
            Text(text = message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }

        Button(
            onClick = { viewModel.save(onSaved = onSaved) },
            enabled = !uiState.isSaving,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text(if (uiState.isSaving) "Сохраняем..." else "Сохранить")
        }

        if (uiState.status == RecipeEditorStatus.READY) {
            OutlinedButton(
                onClick = onDeleteClick,
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Удалить рецепт")
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}


private data class CompositionRowCallbacks(
    val onSelect: (Long) -> Unit,
    val onChange: (String) -> Unit,
    val onRemove: () -> Unit
)

@Composable
private fun CompositionEditorRow(
    row: CompositionRow,
    ingredients: List<IngredientOption>,
    amountError: Boolean,
    callbacks: CompositionRowCallbacks,
    canRemove: Boolean
) {
    var expanded by remember(row.rowId) { mutableStateOf(false) }
    val selected = ingredients.firstOrNull { it.id == row.ingredientId }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selected?.name ?: "Выбрать ингредиент",
                        color = if (selected == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    if (ingredients.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Список пуст") },
                            onClick = { expanded = false }
                        )
                    }
                    ingredients.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("${option.name} (${option.unit})") },
                            onClick = {
                                callbacks.onSelect(option.id)
                                expanded = false
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            OutlinedTextField(
                value = row.amount,
                onValueChange = callbacks.onChange,
                modifier = Modifier.width(104.dp),
                label = { Text(selected?.unit ?: "Кол-во") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = amountError,
                singleLine = true
            )

            IconButton(onClick = callbacks.onRemove, enabled = canRemove) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Удалить ингредиент",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canRemove) 1f else 0.38f)
                )
            }
        }
    }
}

@Composable
private fun ChoiceField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    readOnly: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onSelect,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            singleLine = true,
            readOnly = readOnly,
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Выбрать из списка"
                    )
                }
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
private data class StepRowCallbacks(
    val onTextChange: (String) -> Unit,
    val onMoveUp: () -> Unit,
    val onMoveDown: () -> Unit,
    val onRemove: () -> Unit
)

@Composable
private fun StepEditorRow(
    row: StepRow,
    stepNumber: Int,
    callbacks: StepRowCallbacks,
    canRemove: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Шаг $stepNumber",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row {
                    IconButton(onClick = callbacks.onMoveUp, enabled = canMoveUp) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Шаг вверх",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canMoveUp) 1f else 0.38f)
                        )
                    }
                    IconButton(onClick = callbacks.onMoveDown, enabled = canMoveDown) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Шаг вниз",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canMoveDown) 1f else 0.38f)
                        )
                    }
                    IconButton(onClick = callbacks.onRemove, enabled = canRemove) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Удалить шаг",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canRemove) 1f else 0.38f)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = row.text,
                onValueChange = callbacks.onTextChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Описания шага") },
                minLines = 2
            )
        }
    }
}

private fun errorMessage(error: RecipeEditorError?): String? {
    return when (error) {
        null -> null
        is RecipeEditorError.Invalid -> validationMessage(error.reason)
        is RecipeEditorError.Storage -> error.message
    }
}

private fun validationMessage(reason: RecipeValidationError): String {
    return when (reason) {
        RecipeValidationError.UNKNOWN_INGREDIENT ->
            "Ингредиент не найден на складе, обновите список"
        RecipeValidationError.UNKNOWN_DISH_TYPE ->
            "Выберите вид блюда из списка"
        RecipeValidationError.UNKNOWN_TECHNOLOGY ->
            "Выберите технологию приготовления из списка"
        RecipeValidationError.TECHNOLOGY_NOT_ALLOWED ->
            "Эта технология не подходит для выбранного вида блюда"
        RecipeValidationError.NO_STEPS ->
            "Добавьте хотя бы один шаг приготовления"
        RecipeValidationError.EMPTY_NAME -> "Введите название блюда"
        RecipeValidationError.NO_INGREDIENTS -> "Добавьте хотя бы один ингредиент в состав"
        RecipeValidationError.NON_POSITIVE_AMOUNT ->
            "Количество каждого ингредиента должно быть больше нуля"
        RecipeValidationError.DUPLICATE_INGREDIENT ->
            "Один и тот же ингредиент добавлен в состав дважды"
    }
}