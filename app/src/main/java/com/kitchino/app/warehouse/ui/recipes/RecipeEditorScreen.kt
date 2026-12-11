package com.kitchino.app.warehouse.ui.recipes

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import com.kitchino.app.warehouse.domain.RecipeValidationError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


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
                amountError = invalidReason == RecipeValidationError.NON_POSITIVE_AMOUNT &&
                        (row.amount.toDoubleOrNull() ?: 0.0) <= 0.0,
                ingredientError = invalidReason == RecipeValidationError.NO_INGREDIENTS &&
                        row.ingredientId == null,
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
                    Text("Изображение блюда", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(28.dp)
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Заменить")
                    }
                    Button(
                        onClick = onClear,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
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
    val onSelect: (Long) -> Unit,
    val onChange: (String) -> Unit,
    val onRemove: () -> Unit
)

@Composable
private fun CompositionEditorRow(
    row: CompositionRow,
    ingredients: List<IngredientOption>,
    amountError: Boolean,
    ingredientError: Boolean,
    callbacks: CompositionRowCallbacks,
    canRemove: Boolean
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
                    contentColor = if (ingredientError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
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

    if (pickerOpen) {
        IngredientPickerDialog(
            ingredients = ingredients,
            selectedId = row.ingredientId,
            onSelect = { ingredientId ->
                callbacks.onSelect(ingredientId)
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false }
        )
    }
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

    val categories = remember(ingredients) {
        ingredients.map { it.category }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val subcategories = remember(ingredients, category) {
        ingredients
            .filter { category == null || it.category == category }
            .map { it.subcategory }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val filtered = ingredients.filter { option ->
        (query.isBlank() || option.name.contains(query, ignoreCase = true)) &&
                (category == null || option.category == category) &&
                (subcategory == null || option.subcategory == subcategory)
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
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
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
                        Text("Закрыть", color = MaterialTheme.colorScheme.primary)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Поиск по названию") },
                    singleLine = true
                )

                if (categories.isNotEmpty()) {
                    IngredientFilterChips(
                        title = "Категория",
                        options = categories,
                        selected = category,
                        onSelect = { value ->
                            category = if (category == value) null else value
                            subcategory = null
                        }
                    )
                }

                if (subcategories.isNotEmpty()) {
                    IngredientFilterChips(
                        title = "Подкатегория",
                        options = subcategories,
                        selected = subcategory,
                        onSelect = { value ->
                            subcategory = if (subcategory == value) null else value
                        }
                    )
                }

                Text(
                    text = "Найдено: ${filtered.size}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box(modifier = Modifier.weight(1f)) {
                    if (filtered.isEmpty()) {
                        Text(
                            text = if (ingredients.isEmpty()) {
                                "На складе нет ингредиентов"
                            } else {
                                "Ничего не найдено"
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 150.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filtered) { option ->
                                OptionChip(
                                    label = "${option.name}, ${option.unit}",
                                    selected = option.id == selectedId,
                                    onClick = {
                                        onSelect(option.id)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IngredientFilterChips(
    title: String,
    options: List<String>,
    selected: String?,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipsGrid(options = options, selected = selected, onSelect = onSelect)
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
                label = { Text("Описание шага") },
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
        RecipeValidationError.MISSING_DISH_TYPE -> "Выберите вид блюда"
        RecipeValidationError.MISSING_TECHNOLOGY -> "Выберите технологию приготовления"
        RecipeValidationError.NO_INGREDIENTS -> "Добавьте хотя бы один ингредиент в состав"
        RecipeValidationError.NON_POSITIVE_AMOUNT ->
            "Количество каждого ингредиента должно быть больше нуля"
        RecipeValidationError.DUPLICATE_INGREDIENT ->
            "Один и тот же ингредиент добавлен в состав дважды"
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
    }
}