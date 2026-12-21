package com.kitchino.app.warehouse.ui.recipes

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.kitchino.app.ui.theme.StartScreenColor
import com.kitchino.app.warehouse.data.RecipeImages
import com.kitchino.app.warehouse.domain.MAX_RECIPE_DESCRIPTION_LENGTH
import com.kitchino.app.warehouse.domain.MAX_RECIPE_NAME_LENGTH
import com.kitchino.app.warehouse.domain.MAX_RECIPE_STEPS
import com.kitchino.app.warehouse.domain.MIN_RECIPE_NAME_LENGTH
import com.kitchino.app.warehouse.domain.MIN_RECIPE_STEP_LENGTH
import com.kitchino.app.warehouse.domain.RecipeValidationError
import com.kitchino.app.warehouse.domain.TEXT_RULES_HINT
import com.kitchino.app.warehouse.domain.isValidRecipeStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SEARCH_QUERY_LENGTH = 60


@Composable
fun RecipeEditorScreen(
    uiState: RecipeEditorUiState,
    viewModel: RecipeEditorViewModel,
    onFinished: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current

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
                        val path = uiState.attributes.imagePath
                        viewModel.delete(
                            onDeleted = {
                                RecipeImages.delete(context, path)
                                onFinished()
                            }
                        )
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
    var categoryPickerOpen by remember { mutableStateOf(false) }
    var technologyPickerOpen by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    RecipeImages.import(context, uri)
                }
                if (name != null) viewModel.setImagePath(name)
            }
        }
    }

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
            isError = invalidReason == RecipeValidationError.EMPTY_NAME ||
                    invalidReason == RecipeValidationError.INVALID_NAME,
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
            isError = invalidReason == RecipeValidationError.INVALID_DESCRIPTION,
            minLines = 2
        )

        RecipeImageField(
            imagePath = uiState.attributes.imagePath,
            onPick = {
                pickImage.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onClear = viewModel::clearImagePath
        )

        ChoiceRow(
            label = "Вид блюда",
            value = uiState.attributes.category,
            options = uiState.dishTypes,
            hasError = invalidReason == RecipeValidationError.MISSING_DISH_TYPE,
            onClick = { categoryPickerOpen = true }
        )

        ChoiceRow(
            label = "Технология приготовления",
            value = uiState.attributes.cookingTechnology,
            options = uiState.allowedTechnologies,
            hasError = invalidReason == RecipeValidationError.MISSING_TECHNOLOGY,
            onClick = { technologyPickerOpen = true }
        )

        if (uiState.attributes.category.isNotBlank() && uiState.allowedTechnologies.isEmpty()) {
            Text(
                text = "Для выбранного вида блюда нет разрешённых технологий.",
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
                state = CompositionRowState(
                    amountError = invalidReason == RecipeValidationError.NON_POSITIVE_AMOUNT &&
                            (row.amount.toDoubleOrNull() ?: 0.0) <= 0.0,
                    ingredientError = invalidReason == RecipeValidationError.NO_INGREDIENTS &&
                            row.ingredientId == null,
                    canRemove = uiState.composition.size > 1
                ),
                callbacks = CompositionRowCallbacks(
                    onSelect = { ingredientId ->
                        val duplicate = uiState.composition.any { other ->
                            other.rowId != row.rowId && other.ingredientId == ingredientId
                        }
                        if (duplicate) {
                            Toast.makeText(
                                context,
                                "Этот ингредиент уже есть в составе",
                                Toast.LENGTH_SHORT
                            ).show()
                            false
                        } else {
                            viewModel.setRowIngredient(row.rowId, ingredientId)
                            true
                        }
                    },
                    onChange = { text -> viewModel.setRowAmount(row.rowId, text) },
                    onRemove = { viewModel.removeCompositionRow(row.rowId) }
                ),
            )
        }

        if (uiState.ingredients.isEmpty()) {
            Text(
                text = "На складе нет ингредиентов: сначала добавьте их на экране «Склад».",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        val hasEmptyIngredientRow = uiState.composition.any { it.ingredientId == null }
        OutlinedButton(
            onClick = viewModel::addCompositionRow,
            enabled = !hasEmptyIngredientRow
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text("Добавить ингредиент")
        }

        if (hasEmptyIngredientRow) {
            Text(
                text = "Сначала выберите ингредиент в добавленной строке",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                flags = StepRowFlags(
                    canRemove = uiState.steps.size > 1,
                    canMoveUp = index > 0,
                    canMoveDown = index < uiState.steps.size - 1,
                    hasError = invalidReason == RecipeValidationError.INVALID_STEP &&
                            row.text.isNotBlank() &&
                            !isValidRecipeStep(row.text)
                )
            )
        }

        val hasEmptyStepRow = uiState.steps.any { it.text.isBlank() }
        OutlinedButton(
            onClick = viewModel::addStepRow,
            enabled = !hasEmptyStepRow && uiState.steps.size < MAX_RECIPE_STEPS
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text("Добавить шаг")
        }

        if (hasEmptyStepRow) {
            Text(
                text = "Сначала заполните описание последнего шага",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (uiState.steps.size >= MAX_RECIPE_STEPS) {
            Text(
                text = "В рецепте может быть не более $MAX_RECIPE_STEPS шагов",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val message = errorMessage(uiState.error)
        if (message != null) {
            Text(text = message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }

        Button(
            onClick = { viewModel.save(onSaved = onSaved) },
            enabled = !uiState.isSaving && uiState.canSave,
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

    if (categoryPickerOpen) {
        ChoicePickerDialog(
            title = "Вид блюда",
            options = uiState.dishTypes,
            selected = uiState.attributes.category,
            onSelect = viewModel::setCategory,
            onDismiss = { categoryPickerOpen = false }
        )
    }

    if (technologyPickerOpen) {
        ChoicePickerDialog(
            title = "Технология приготовления",
            options = uiState.allowedTechnologies,
            selected = uiState.attributes.cookingTechnology,
            onSelect = viewModel::setCookingTechnology,
            onDismiss = { technologyPickerOpen = false }
        )
    }
}

@Composable
private fun RecipeImageField(
    imagePath: String?,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (imagePath == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Изображения нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = onPick) {
                        Text("Добавить изображение")
                    }
                }
            } else {
                AsyncImage(
                    model = RecipeImages.file(context, imagePath),
                    contentDescription = "Изображение блюда",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(28.dp)
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Заменить")
                    }
                    Button(
                        onClick = onClear,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Удалить")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    value: String,
    options: List<String>,
    hasError: Boolean,
    onClick: () -> Unit
) {
    val isStatic = options.size == 1 && value.isNotBlank()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isStatic) { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = value.ifBlank { "Не выбрано" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        hasError -> MaterialTheme.colorScheme.error
                        value.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
            if (!isStatic) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Выбрать",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val fontSize = when {
        label.length <= 10 -> 14.sp
        label.length <= 14 -> 13.sp
        label.length <= 18 -> 12.sp
        label.length <= 24 -> 11.sp
        else -> 10.sp
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        label = {
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}
@Composable
private fun ChoicePickerDialog(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        },
        text = {
            if (options.isEmpty()) {
                Text("Нет доступных вариантов", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ChipsGrid(
                    options = options,
                    selected = selected,
                    onSelect = { option ->
                        onSelect(option)
                        onDismiss()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
@Composable
private fun ChipsGrid(
    options: List<String>,
    selected: String?,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { option ->
                    Box(modifier = Modifier.weight(1f)) {
                        FilterChip(
                            selected = option == selected,
                            onClick = { onSelect(option) },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text(
                                    text = option,
                                    modifier = Modifier.fillMaxWidth(),
                                    fontSize = choiceFontSize(option.length),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun choiceFontSize(length: Int) = when {
    length <= 12 -> 14.sp
    length <= 16 -> 13.sp
    length <= 20 -> 12.sp
    else -> 11.sp
}

private data class CompositionRowCallbacks(
    val onSelect: (Long) -> Boolean,
    val onChange: (String) -> Unit,
    val onRemove: () -> Unit
)

private data class CompositionRowState(
    val amountError: Boolean,
    val ingredientError: Boolean,
    val canRemove: Boolean
)

@Composable
private fun CompositionEditorRow(
    row: CompositionRow,
    ingredients: List<IngredientOption>,
    state: CompositionRowState,
    callbacks: CompositionRowCallbacks
) {
    var pickerOpen by remember(row.rowId) { mutableStateOf(false) }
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

            OutlinedButton(
                onClick = { pickerOpen = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (state.ingredientError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text(
                    text = selected?.let { "${it.name} (${it.unit})" }
                        ?: "Выбрать ингредиент",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

            }

            Spacer(Modifier.width(8.dp))

            OutlinedTextField(
                value = row.amount,
                onValueChange = callbacks.onChange,
                modifier = Modifier.width(104.dp),
                label = { Text(selected?.unit ?: "Кол-во") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = state.amountError,
                singleLine = true
            )

            IconButton(onClick = callbacks.onRemove, enabled = state.canRemove) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Удалить ингредиент",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (state.canRemove) 1f else 0.38f)
                )
            }
        }
    }

    if (pickerOpen) {
        IngredientPickerDialog(
            ingredients = ingredients,
            selectedId = row.ingredientId,
            onSelect = { ingredientId ->
                if (callbacks.onSelect(ingredientId)) {
                    pickerOpen = false
                }
            },
            onDismiss = { pickerOpen = false }
        )
    }
}

private const val NO_CATEGORY = "Без категории"
private const val NO_SUBCATEGORY = "Без подкатегории"

private data class IngredientSubcategoryGroup(
    val subcategory: String,
    val ingredients: List<IngredientOption>
)

private data class IngredientCategoryGroup(
    val category: String,
    val subcategories: List<IngredientSubcategoryGroup>
)

private data class IngredientNavigation(
    val tree: List<IngredientCategoryGroup>,
    val category: String?,
    val subcategory: String?
)

private fun buildIngredientTree(ingredients: List<IngredientOption>): List<IngredientCategoryGroup> {
    return ingredients
        .groupBy { it.category.ifBlank { NO_CATEGORY } }
        .map { (category, items) ->
            IngredientCategoryGroup(
                category = category,
                subcategories = items
                    .groupBy { it.subcategory.ifBlank { NO_SUBCATEGORY } }
                    .map { (subcategory, group) ->
                        IngredientSubcategoryGroup(
                            subcategory = subcategory,
                            ingredients = group.sortedBy { it.name }
                        )
                    }
                    .sortedBy { it.subcategory }
            )
        }
        .sortedBy { it.category }
}

@Composable
private fun IngredientPickerDialog(
    ingredients: List<IngredientOption>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var subcategory by remember { mutableStateOf<String?>(null) }

    val tree = remember(ingredients) { buildIngredientTree(ingredients) }
    val searchResults = remember(ingredients, query) {
        if (query.isBlank()) {
            emptyList()
        } else {
            ingredients.filter { it.name.contains(query, ignoreCase = true) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Выбор ингредиента",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Закрыть", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(MAX_SEARCH_QUERY_LENGTH) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Поиск по названию") },
                    singleLine = true
                )

                if (query.isNotBlank()) {
                    IngredientSearchResults(
                        modifier = Modifier.weight(1f),
                        results = searchResults,
                        selectedId = selectedId,
                        onSelect = onSelect,
                        onDismiss = onDismiss
                    )
                } else {
                    IngredientBrowser(
                        modifier = Modifier.weight(1f),
                        navigation = IngredientNavigation(tree, category, subcategory),
                        selectedId = selectedId,
                        actions = IngredientBrowserActions(
                            onSelect = onSelect,
                            onDismiss = onDismiss,
                            onNavigate = { nextCategory, nextSubcategory ->
                                category = nextCategory
                                subcategory = nextSubcategory
                            }
                        )
                    )
                }
            }
        }
    }
}

private data class IngredientBrowserActions(
    val onSelect: (Long) -> Unit,
    val onDismiss: () -> Unit,
    val onNavigate: (String?, String?) -> Unit
)

@Composable
private fun IngredientBrowser(
    modifier: Modifier,
    navigation: IngredientNavigation,
    selectedId: Long?,
    actions: IngredientBrowserActions
) {
    val activeCategory = navigation.tree.firstOrNull { it.category == navigation.category }
    val activeSubcategory = activeCategory?.subcategories
        ?.firstOrNull { it.subcategory == navigation.subcategory }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        if (navigation.category != null) {
            PickerBreadcrumbs(
                label = breadcrumbLabel(navigation.category, navigation.subcategory),
                onBack = {
                    if (navigation.subcategory == null) {
                        actions.onNavigate(null, null)
                    } else {
                        actions.onNavigate(navigation.category, null)
                    }
                }
            )
        }
        when {
            activeSubcategory != null -> activeSubcategory.ingredients.forEach { option ->
                IngredientRow(
                    option = option,
                    subtitle = option.unit,
                    selected = option.id == selectedId,
                    onClick = {
                        actions.onSelect(option.id)
                        actions.onDismiss()
                    }
                )
            }
            activeCategory != null -> activeCategory.subcategories.forEach { group ->
                PickerRow(
                    title = group.subcategory,
                    subtitle = "Ингредиентов: ${group.ingredients.size}",
                    onClick = { actions.onNavigate(navigation.category, group.subcategory) }
                )
            }
            else -> navigation.tree.forEach { group ->
                PickerRow(
                    title = group.category,
                    subtitle = "Подкатегорий: ${group.subcategories.size}",
                    onClick = { actions.onNavigate(group.category, null) }
                )
            }
        }
    }
}

@Composable
private fun IngredientSearchResults(
    modifier: Modifier,
    results: List<IngredientOption>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    if (results.isEmpty()) {
        Text(
            text = "Ничего не найдено",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        results.forEach { option ->
            IngredientRow(
                option = option,
                subtitle = "${option.category} / ${option.subcategory}",
                selected = option.id == selectedId,
                onClick = {
                    onSelect(option.id)
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun PickerRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IngredientRow(
    option: IngredientOption,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.name,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Text("выбрано", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun PickerBreadcrumbs(
    label: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onBack)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("←", color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun breadcrumbLabel(category: String?, subcategory: String?): String {
    return when {
        category == null -> ""
        subcategory == null -> category
        else -> "$category / $subcategory"
    }
}

private data class StepRowCallbacks(
    val onTextChange: (String) -> Unit,
    val onMoveUp: () -> Unit,
    val onMoveDown: () -> Unit,
    val onRemove: () -> Unit
)

private data class StepRowFlags(
    val canRemove: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
    val hasError: Boolean = false
)

@Composable
private fun StepEditorRow(
    row: StepRow,
    stepNumber: Int,
    callbacks: StepRowCallbacks,
    flags: StepRowFlags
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
                    IconButton(onClick = callbacks.onMoveUp, enabled = flags.canMoveUp) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Шаг вверх",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (flags.canMoveUp) 1f else 0.38f)
                        )
                    }
                    IconButton(onClick = callbacks.onMoveDown, enabled = flags.canMoveDown) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Шаг вниз",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (flags.canMoveDown) 1f else 0.38f)
                        )
                    }
                    IconButton(onClick = callbacks.onRemove, enabled = flags.canRemove) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Удалить шаг",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (flags.canRemove) 1f else 0.38f)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = row.text,
                onValueChange = callbacks.onTextChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Описание шага") },
                isError = flags.hasError,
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
        RecipeValidationError.EMPTY_NAME -> "Введите название блюда"
        RecipeValidationError.INVALID_NAME ->
            "Название блюда — от $MIN_RECIPE_NAME_LENGTH до $MAX_RECIPE_NAME_LENGTH " +
                    "символов, минимум одна буква; $TEXT_RULES_HINT"
        RecipeValidationError.INVALID_DESCRIPTION ->
            "Описание — не более $MAX_RECIPE_DESCRIPTION_LENGTH символов, " +
                    "минимум одна буква; $TEXT_RULES_HINT"
        RecipeValidationError.INVALID_STEP ->
            "Шаг — не короче $MIN_RECIPE_STEP_LENGTH символов, " +
                    "минимум одна буква; $TEXT_RULES_HINT"
        RecipeValidationError.MISSING_DISH_TYPE -> "Выберите вид блюда"
        RecipeValidationError.MISSING_TECHNOLOGY -> "Выберите технологию приготовления"
        RecipeValidationError.NO_INGREDIENTS -> "Добавьте хотя бы один ингредиент в состав"
        RecipeValidationError.NON_POSITIVE_AMOUNT ->
            "Количество каждого ингредиента должно быть больше нуля"
        RecipeValidationError.DUPLICATE_INGREDIENT ->
            "Один и тот же ингредиент добавлен в состав дважды"
        RecipeValidationError.DUPLICATE_RECIPE_NAME ->
            "Рецепт с таким названием уже есть"
        RecipeValidationError.DUPLICATE_RECIPE ->
            "Такой рецепт уже есть: совпадают состав и шаги"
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
        RecipeValidationError.TOO_MANY_STEPS ->
            "В рецепте может быть не более $MAX_RECIPE_STEPS шагов"
    }
}