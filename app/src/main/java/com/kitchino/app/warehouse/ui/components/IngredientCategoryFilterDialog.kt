package com.kitchino.app.warehouse.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val DIALOG_CONTENT_HEIGHT = 480
private const val SHORT_LABEL_LENGTH = 12

data class CategoryFilterNode(
    val name: String,
    val subcategories: List<String>
)

data class IngredientCategorySelection(
    val categories: Map<String, Set<String>> = emptyMap()
) {
    fun isEmpty(): Boolean = categories.isEmpty()

    fun matches(category: String, subcategory: String): Boolean {
        if (categories.isEmpty()) return true
        val selectedSubcategories = categories[category] ?: return false
        return selectedSubcategories.isEmpty() || subcategory in selectedSubcategories
    }
}

data class IngredientFilterResult(
    val selection: IngredientCategorySelection = IngredientCategorySelection(),
    val selectedDayStart: Long? = null
)

data class IngredientFilterDialogState(
    val title: String,
    val tree: List<CategoryFilterNode>,
    val selection: IngredientCategorySelection,
    val enabledCategories: Set<String>,
    val enabledSubcategories: Set<Pair<String, String>>,
    val isDateEnabled: Boolean = false,
    val selectedDayStart: Long? = null
)

@Composable
fun IngredientFilterButton(
    isActive: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(8.dp)) {
        Icon(
            imageVector = Icons.Filled.FilterList,
            contentDescription = "Фильтры",
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = if (isActive) "Фильтры (вкл)" else "Фильтры",
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun IngredientCategoryFilterDialog(
    state: IngredientFilterDialogState,
    onApply: (IngredientFilterResult) -> Unit,
    onDismiss: () -> Unit
) {
    var selection by remember { mutableStateOf(state.selection) }
    var selectedDayStart by remember { mutableStateOf(state.selectedDayStart) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = state.title,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            IngredientCategoryFilterContent(
                state = state,
                selection = selection,
                selectedDayStart = selectedDayStart,
                onSelectionChange = { selection = it },
                onDayChange = { selectedDayStart = it }
            )
        },
        confirmButton = {
            TextButton(onClick = { onApply(IngredientFilterResult(selection, selectedDayStart)) }) {
                Text("Применить", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onApply(IngredientFilterResult()) }) {
                    Text("Сбросить", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Отмена", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    )
}

@Composable
private fun IngredientCategoryFilterContent(
    state: IngredientFilterDialogState,
    selection: IngredientCategorySelection,
    selectedDayStart: Long?,
    onSelectionChange: (IngredientCategorySelection) -> Unit,
    onDayChange: (Long?) -> Unit
) {
    var expandedCategories by remember { mutableStateOf(selection.categories.keys) }
    var isDateExpanded by remember { mutableStateOf(true) }
    var isCalendarOpen by remember { mutableStateOf(false) }

    val toggleCategory: (String) -> Unit = { category ->
        val categories = if (selection.categories.containsKey(category)) {
            selection.categories - category
        } else {
            selection.categories + (category to emptySet<String>())
        }
        onSelectionChange(selection.copy(categories = categories))
    }
    val toggleSubcategory: (String, String) -> Unit = { category, subcategory ->
        val current = selection.categories[category].orEmpty()
        val next = if (subcategory in current) current - subcategory else current + subcategory
        val categories = if (next.isEmpty()) {
            selection.categories - category
        } else {
            selection.categories + (category to next)
        }
        onSelectionChange(selection.copy(categories = categories))
    }
    val toggleExpanded: (String) -> Unit = { category ->
        expandedCategories = if (category in expandedCategories) {
            expandedCategories - category
        } else {
            expandedCategories + category
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(DIALOG_CONTENT_HEIGHT.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (state.isDateEnabled) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Дата",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 8.dp, bottom = 4.dp)
                        )
                        IconButton(onClick = { isDateExpanded = !isDateExpanded }) {
                            Icon(
                                imageVector = if (isDateExpanded) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (isDateExpanded) {
                                    "Свернуть раздел"
                                } else {
                                    "Развернуть раздел"
                                },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (isDateExpanded) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DateChip(
                                modifier = Modifier.weight(1f),
                                label = selectedDayStart?.let(::formatSelectedDay) ?: "Выбрать дату",
                                selected = selectedDayStart != null,
                                onClick = { isCalendarOpen = true }
                            )
                            DateChip(
                                modifier = Modifier.weight(1f),
                                label = "Все дни",
                                selected = selectedDayStart == null,
                                onClick = { onDayChange(null) }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
            if (state.tree.isEmpty()) {
                item {
                    Text(
                        text = "Категории не заданы",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(state.tree, key = { it.name }) { node ->
                CategoryFilterRow(
                    state = CategoryFilterRowState(
                        node = node,
                        isExpanded = node.name in expandedCategories,
                        selection = selection,
                        isEnabled = node.name in state.enabledCategories,
                        enabledSubcategories = state.enabledSubcategories
                    ),
                    onToggleCategory = { toggleCategory(node.name) },
                    onToggleSubcategory = { subcategory -> toggleSubcategory(node.name, subcategory) },
                    onToggleExpanded = { toggleExpanded(node.name) }
                )
            }
        }

        if (isCalendarOpen) {
            DayPickerDialog(
                initialDayStart = selectedDayStart,
                onSelect = { dayStart ->
                    onDayChange(dayStart)
                    isCalendarOpen = false
                },
                onDismiss = { isCalendarOpen = false }
            )
        }
    }
}

private data class CategoryFilterRowState(
    val node: CategoryFilterNode,
    val isExpanded: Boolean,
    val selection: IngredientCategorySelection,
    val isEnabled: Boolean,
    val enabledSubcategories: Set<Pair<String, String>>
)

@Composable
private fun DateChip(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 14.sp) },
        modifier = modifier,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPickerDialog(
    initialDayStart: Long?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDayStart?.let(::localDayStartToUtcMillis),
        selectableDates = NoFutureDates
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = pickerState.selectedDateMillis
                    if (selected != null) {
                        onSelect(utcMillisToLocalDayStart(selected))
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("Ок", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
            }
        }
    ) {
        DatePicker(
            state = pickerState,
            showModeToggle = false,
            title = {
                Text(
                    text = "Выберите дату",
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            headline = {
                Text(
                    text = pickerState.selectedDateMillis?.let(::formatUtcDay) ?: "Дата не выбрана",
                    modifier = Modifier.padding(start = 24.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private val NoFutureDates = object : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
        return utcTimeMillis <= latestSelectableUtcMillis()
    }

    override fun isSelectableYear(year: Int): Boolean {
        return year <= currentLocalYear()
    }
}

private fun latestSelectableUtcMillis(): Long {
    val local = Calendar.getInstance()
    local.timeInMillis = System.currentTimeMillis()
    local.set(Calendar.HOUR_OF_DAY, 0)
    local.set(Calendar.MINUTE, 0)
    local.set(Calendar.SECOND, 0)
    local.set(Calendar.MILLISECOND, 0)
    return localDayStartToUtcMillis(local.timeInMillis)
}

private fun currentLocalYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

private fun localDayStartToUtcMillis(localMillis: Long): Long {
    val local = Calendar.getInstance()
    local.timeInMillis = localMillis
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utc.clear()
    utc.set(
        local.get(Calendar.YEAR),
        local.get(Calendar.MONTH),
        local.get(Calendar.DAY_OF_MONTH)
    )
    return utc.timeInMillis
}

private fun utcMillisToLocalDayStart(utcMillis: Long): Long {
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utc.timeInMillis = utcMillis
    val local = Calendar.getInstance()
    local.clear()
    local.set(
        utc.get(Calendar.YEAR),
        utc.get(Calendar.MONTH),
        utc.get(Calendar.DAY_OF_MONTH)
    )
    return local.timeInMillis
}

private fun formatSelectedDay(localMillis: Long): String =
    SimpleDateFormat("dd.MM.yyyy", Locale("ru")).format(Date(localMillis))

private fun formatUtcDay(utcMillis: Long): String =
    formatSelectedDay(utcMillisToLocalDayStart(utcMillis))

@Composable
private fun CategoryFilterRow(
    state: CategoryFilterRowState,
    onToggleCategory: () -> Unit,
    onToggleSubcategory: (String) -> Unit,
    onToggleExpanded: () -> Unit
) {
    val selectedSubcategories = state.selection.categories[state.node.name].orEmpty()
    val isWholeSelected = state.selection.categories.containsKey(state.node.name) &&
            selectedSubcategories.isEmpty()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = isWholeSelected,
                onClick = onToggleCategory,
                enabled = isWholeSelected || state.isEnabled,
                label = {
                    Text(
                        text = categoryLabel(state.node.name, selectedSubcategories.size),
                        fontSize = labelFontSize(state.node.name)
                    )
                },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
            if (state.node.subcategories.isNotEmpty()) {
                IconButton(onClick = onToggleExpanded) {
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
                    val isChosen = subcategory in selectedSubcategories
                    FilterChip(
                        selected = isChosen,
                        onClick = { onToggleSubcategory(subcategory) },
                        enabled = isChosen || (state.node.name to subcategory) in state.enabledSubcategories,
                        label = { Text(subcategory, fontSize = labelFontSize(subcategory)) },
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

private fun categoryLabel(category: String, selectedCount: Int): String =
    if (selectedCount == 0) category else "$category · $selectedCount"

private fun labelFontSize(label: String) = if (label.length <= SHORT_LABEL_LENGTH) 14.sp else 12.sp