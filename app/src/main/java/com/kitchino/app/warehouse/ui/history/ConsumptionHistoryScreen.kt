package com.kitchino.app.warehouse.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.warehouse.data.dao.HistoryRow
import com.kitchino.app.warehouse.domain.REASON_EXPIRED
import com.kitchino.app.warehouse.domain.REASON_SUPPLY
import com.kitchino.app.warehouse.domain.formatSignedQuantity
import com.kitchino.app.warehouse.domain.reasonLabel
import com.kitchino.app.warehouse.ui.components.CategoryFilterNode
import com.kitchino.app.warehouse.ui.components.IngredientCategoryFilterDialog
import com.kitchino.app.warehouse.ui.components.IngredientCategorySelection
import com.kitchino.app.warehouse.ui.components.IngredientFilterButton
import com.kitchino.app.warehouse.ui.components.IngredientFilterDialogState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val KIND_SUPPLY = 0

@Composable
fun ConsumptionHistoryScreen(rows: List<HistoryRow>) {
    var selection by remember { mutableStateOf(IngredientCategorySelection()) }
    var selectedDayStart by remember { mutableStateOf<Long?>(null) }
    var showFilterDialog by remember { mutableStateOf(false) }

    if (rows.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Движений по складу пока нет",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val tree = remember(rows) { buildHistoryTree(rows) }
    val visibleRows = rows.filter { row ->
        (selectedDayStart == null || dayStart(row.timestamp) == selectedDayStart) &&
                selection.matches(row.category, row.subcategory)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            IngredientFilterButton(
                isActive = !selection.isEmpty() || selectedDayStart != null,
                onClick = { showFilterDialog = true }
            )
        }

        if (visibleRows.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Не найдено",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleRows, key = { "${it.kind}-${it.rowId}" }) { row ->
                    HistoryCard(row)
                }
            }
        }
    }

    if (showFilterDialog) {
        IngredientCategoryFilterDialog(
            state = IngredientFilterDialogState(
                title = "Фильтрация истории",
                tree = tree,
                selection = selection,
                enabledCategories = rows.map { it.category }.filter { it.isNotEmpty() }.toSet(),
                enabledSubcategories = rows
                    .filter { it.category.isNotEmpty() && it.subcategory.isNotEmpty() }
                    .map { it.category to it.subcategory }
                    .toSet(),
                isDateEnabled = true,
                selectedDayStart = selectedDayStart
            ),
            onApply = { result ->
                selection = result.selection
                selectedDayStart = result.selectedDayStart
                showFilterDialog = false
            },
            onDismiss = { showFilterDialog = false }
        )
    }
}

private fun dayStart(millis: Long): Long {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = millis
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    return calendar.timeInMillis
}

private fun buildHistoryTree(rows: List<HistoryRow>): List<CategoryFilterNode> {
    return rows
        .filter { it.category.isNotEmpty() }
        .groupBy { it.category }
        .map { (category, items) ->
            CategoryFilterNode(
                name = category,
                subcategories = items
                    .map { it.subcategory }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()
            )
        }
        .sortedBy { it.name }
}

@Composable
private fun HistoryCard(row: HistoryRow) {
    val isSupply = row.kind == KIND_SUPPLY
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colors.surfaceContainer,
            contentColor = colors.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = row.ingredientName,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface
                )
                Text(
                    text = formatSignedQuantity(row.signedAmount, row.unit),
                    fontWeight = FontWeight.Medium,
                    color = if (isSupply) colors.secondary else colors.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTimestamp(row.timestamp),
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = reasonLabel(row.reason),
                    fontSize = 12.sp,
                    color = chipContentColor(row.reason),
                    modifier = Modifier
                        .background(
                            color = chipBackground(row.reason),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            val author = row.employeeName
            val dish = row.dishName
            if (author != null || dish != null) {
                Text(
                    text = listOfNotNull(author, dish).joinToString(" · "),
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    val format = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
    return format.format(Date(millis))
}

@Composable
private fun chipBackground(reason: String): Color {
    return when (reason) {
        REASON_EXPIRED -> MaterialTheme.colorScheme.tertiaryContainer
        REASON_SUPPLY -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
}

@Composable
private fun chipContentColor(reason: String): Color {
    return when (reason) {
        REASON_EXPIRED -> MaterialTheme.colorScheme.onTertiaryContainer
        REASON_SUPPLY -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}