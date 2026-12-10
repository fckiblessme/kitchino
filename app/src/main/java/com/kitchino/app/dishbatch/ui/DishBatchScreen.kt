package com.kitchino.app.dishbatch.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kitchino.app.dishbatch.data.DecisionType
import com.kitchino.app.dishbatch.data.DishBatchEntity
import com.kitchino.app.dishbatch.data.Status
import com.kitchino.app.dishbatch.domain.DiscountDecision
import com.kitchino.app.ui.theme.DishButtonColor
import com.kitchino.app.ui.theme.KitchinoTheme
import com.kitchino.app.ui.theme.LightOrange
import com.kitchino.app.ui.theme.LightRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ScreenHorizontalPadding = 16.dp
private val ScreenVerticalPadding = 12.dp
private val CardSpacing = 10.dp
private val CardCorner = RoundedCornerShape(18.dp)
private val CardInnerPadding = 16.dp
private val ButtonCorner = RoundedCornerShape(12.dp)
private val ChipRowPadding = 4.dp

private val UrgentThresholdMs = 60 * 60 * 1000L
private val DayThresholdMs = 24 * 60 * 60 * 1000L

private const val SAMPLE_MADE_AT = 1_760_000_000_000L
private const val SAMPLE_LIFETIME = 3_600_000L

private enum class BatchFilter(val label: String) {
    ALL("Все"),
    FRESH("Свежие"),
    DISCOUNTED("Со скидкой"),
    WRITE_OFF("На списание")
}

private enum class BatchSort(val label: String) {
    BY_EXPIRY("По истечении"),
    BY_QUANTITY("По количеству"),
    BY_NAME("По названию")
}

@Composable
fun DishBatchScreen(viewModel: DishBatchViewModel) {
    val batches by viewModel.activeBatchesWithDecisions.collectAsState()
    val isSelling by viewModel.isSelling.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect {
            message -> snackbarHostState.showSnackbar(message)
        }
    }
    DishBatchContent(
        batches = batches,
        isSelling = isSelling,
        onApply = { item -> viewModel.applyDecision(item) },
        onSell = { item, qty, onSuccess -> viewModel.recordSale(item, qty, onSuccess) },
        onWriteOff = { item -> viewModel.writeOffBatch(item) },
        snackbarHostState = snackbarHostState
    )
}

@Composable
fun DishBatchContent(
    batches: List<BatchUI>,
    isSelling: Boolean = false,
    onApply: (BatchUI) -> Unit,
    onSell: (BatchUI, Int, ()->Unit) -> Unit,
    onWriteOff: (BatchUI) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    if (batches.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Нет партий блюд")
        }
        return
    }

    var searchText by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(BatchFilter.ALL) }
    var sort by remember { mutableStateOf(BatchSort.BY_EXPIRY) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMillis = System.currentTimeMillis()
        }
    }

    val visibleBatches = remember(batches, searchText, filter, sort) {
        val query = searchText.trim()
        batches
            .filter { item ->
                val matchesText = item.dishName.contains(query, ignoreCase = true)
                val matchesFilter = when (filter) {
                    BatchFilter.ALL -> true
                    BatchFilter.FRESH -> item.discountDecision.decisionType == DecisionType.NO_ACTION
                    BatchFilter.DISCOUNTED -> item.discountDecision.decisionType == DecisionType.DISCOUNT
                    BatchFilter.WRITE_OFF -> item.discountDecision.decisionType == DecisionType.WRITE_OFF
                }
                matchesText && matchesFilter
            }
            .sortedWith(
                when (sort) {
                    BatchSort.BY_EXPIRY -> compareBy { it.dishBatchEntity.expiresAt }
                    BatchSort.BY_QUANTITY -> compareByDescending { it.dishBatchEntity.quantity }
                    BatchSort.BY_NAME -> compareBy { it.dishName.lowercase(Locale.getDefault()) }
                }
            )
    }

    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenHorizontalPadding, vertical = ChipRowPadding),
                label = { Text("Поиск по названию блюда") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Поиск") },
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BatchFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ScreenHorizontalPadding, vertical = ChipRowPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Сортировка:", style = MaterialTheme.typography.bodySmall)
                BatchSort.entries.forEach { s ->
                    FilterChip(
                        selected = sort == s,
                        onClick = { sort = s },
                        label = { Text(s.label) }
                    )
                }
            }

            val expiringSoon = visibleBatches.count {
                val remaining = it.dishBatchEntity.expiresAt - nowMillis
                remaining in 1..DayThresholdMs
            }
            val discountCount = visibleBatches.count {
                it.discountDecision.decisionType == DecisionType.DISCOUNT
            }
            Text(
                "Всего партий: ${visibleBatches.size} · Со скидкой: $discountCount · Истекает сегодня: $expiringSoon",
                modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (visibleBatches.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Ничего не найдено по заданным фильтрам")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        horizontal = ScreenHorizontalPadding,
                        vertical = ScreenVerticalPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(CardSpacing)
                ) {
                    items(
                        visibleBatches,
                        key = { it.dishBatchEntity.idDishBatch }
                    ) { item ->
                        SwipeableBatchCard(
                            item = item,
                            isSelling = isSelling,
                            nowMillis = nowMillis,
                            snackbarHostState = snackbarHostState,
                            onApply = onApply,
                            onSell = onSell,
                            onWriteOff = onWriteOff
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}


private fun decisionMessage(item: BatchUI): String = when (item.discountDecision.decisionType) {
    DecisionType.NO_ACTION ->
        "Партия #${item.dishBatchEntity.idDishBatch} оставлена без изменений"
    DecisionType.DISCOUNT ->
        "Скидка ${item.discountDecision.discountPercent?.toInt()}% применена к партии «${item.dishName}»"
    DecisionType.WRITE_OFF ->
        "Партия «${item.dishName}» списана"
}

private fun remainingText(remainingMs: Long): String = when {
    remainingMs <= 0 -> "просрочено"
    remainingMs < 60_000L -> "менее минуты"
    remainingMs < UrgentThresholdMs -> "через ${remainingMs / 60_000L} мин"
    else -> "через ${remainingMs / 3_600_000L} ч ${(remainingMs % 3_600_000L) / 60_000L} мин"
}

@Composable
private fun SwipeableBatchCard(
    item: BatchUI,
    isSelling: Boolean = false,
    nowMillis: Long,
    snackbarHostState: SnackbarHostState,
    onApply: (BatchUI) -> Unit,
    onSell: (BatchUI, Int, ()->Unit) -> Unit,
    onWriteOff: (BatchUI) -> Unit
) {
    val scope = rememberCoroutineScope()

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (item.discountDecision.decisionType == DecisionType.NO_ACTION) {
                        scope.launch {
                            snackbarHostState.showSnackbar("По этой партии скидка не рекомендована")
                        }
                        false
                    } else {
                        onApply(item)
                        false
                    }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onWriteOff(item)
                    false
                }
                else -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val background: Color
            val label: String
            val icon: androidx.compose.ui.graphics.vector.ImageVector
            val contentAlignment: Alignment
            when (dismissState.targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    background = LightRed
                    label = "Применить скидку"
                    icon = Icons.Filled.Check
                    contentAlignment = Alignment.CenterStart
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    background = LightOrange
                    label = "Списать"
                    icon = Icons.Filled.Delete
                    contentAlignment = Alignment.CenterEnd
                }
                else -> {
                    background = Color.Transparent
                    label = ""
                    icon = Icons.Filled.Check
                    contentAlignment = Alignment.CenterStart
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = ChipRowPadding)
                    .clip(CardCorner)
                    .background(background),
                contentAlignment = contentAlignment
            ) {
                if (label.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val foreground = when (dismissState.targetValue) {
                            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onTertiaryContainer
                        }
                        Icon(icon, contentDescription = null, tint = foreground)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(label, color = foreground)
                    }
                }
            }
        }
    ) {
        DishBatchCard(
            item = item,
            isSelling = isSelling,
            nowMillis = nowMillis,
            onApply = {
                onApply(item)
            },
            onSell = { qty, onSuccess -> onSell(item, qty, onSuccess) },
            onWriteOff = { onWriteOff(item)}
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DishBatchCard(
    item: BatchUI,
    isSelling: Boolean = false,
    nowMillis: Long,
    onApply: () -> Unit,
    onSell: (Int, ()->Unit) -> Unit,
    onWriteOff: (BatchUI) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val (statusColor, badgeText) = when (item.discountDecision.decisionType) {
        DecisionType.NO_ACTION -> DishButtonColor to "Без действия"
        DecisionType.DISCOUNT -> colors.primary to "Скидка ${item.discountDecision.discountPercent?.toInt()}%"
        DecisionType.WRITE_OFF -> colors.error to "К списанию"
    }
    val remaining = item.dishBatchEntity.expiresAt - nowMillis
    val isUrgent = remaining <= UrgentThresholdMs
    var showDialog by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardCorner,
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(
            1.dp,
            if (isUrgent) colors.error.copy(alpha = 0.6f) else colors.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CardInnerPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Партия #${item.dishBatchEntity.idDishBatch}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusColor.copy(alpha = 0.1f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    item.dishName,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface
                )
                Text(
                    formatBatchPrice(item.dishBatchEntity.basePriceKopecks, item.appliedDiscountPercent),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Остаток", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text("${item.dishBatchEntity.quantity} порц.", style = MaterialTheme.typography.titleMedium)
                }
                Column(
                    modifier = Modifier.weight(2f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Срок годности", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(
                        remainingText(remaining).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isUrgent) colors.error else colors.onSurface
                    )
                    Text(formatTime(item.dishBatchEntity.expiresAt), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Приготовлено ${formatTime(item.dishBatchEntity.madeAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                Text(
                    "Сотрудник: ${item.employeeName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ButtonCorner)
                    .background(colors.surfaceVariant.copy(alpha = 0.45f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Рекомендация", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(item.discountDecision.discountReason, style = MaterialTheme.typography.bodyMedium)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = { showDialog = true },
                    enabled = !isSelling,
                    shape = ButtonCorner,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),

                ) {
                    Text("Продать")
                }
                TextButton(onClick = onApply, shape = ButtonCorner) {
                    Text("Применить рекомендацию")
                }
            }

            if (showDialog) {
                SellDialog(
                    item = item,
                    isSelling = isSelling,
                    onConfirm = {quantity, onSuccess ->
                        onSell(quantity) {
                            showDialog = false
                            onSuccess()
                        }
                    },
                    onWriteOff = { batch ->
                        if (!isSelling) {
                            onWriteOff(batch)
                        }
                    },
                    onDismiss = {
                        if (!isSelling) {
                            showDialog = false
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SellDialog(
    item: BatchUI,
    isSelling: Boolean = false,
    onConfirm: (Int, ()->Unit) -> Unit,
    onWriteOff: (BatchUI) -> Unit,
    onDismiss: () -> Unit
) {
    val dismissWhenIdle = { if (!isSelling) onDismiss() }
    var checkedAt by remember(item.dishBatchEntity.idDishBatch) {
        mutableStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(item.dishBatchEntity.idDishBatch) {
        while (true) {
            checkedAt = System.currentTimeMillis()
            delay(1_000)
        }
    }
    if (item.dishBatchEntity.expiresAt <= checkedAt) {
        AlertDialog(
            onDismissRequest = dismissWhenIdle,
            title = { Text("Срок годности истёк") },
            text = {
                Text("Блюдо «${item.dishName}» просрочено. Нельзя травить гостей. Спишите блюдо.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onWriteOff(item)
                        dismissWhenIdle()
                    },
                    enabled = !isSelling
                ) {
                    Text("Списать")
                }
            },
            dismissButton = {
                TextButton(onClick = dismissWhenIdle, enabled = !isSelling) {
                    Text("Закрыть")
                }
            }
        )
        return
    }
    var quantityText by remember { mutableStateOf("") }
    val quantity = quantityText.toIntOrNull() ?: 0
    val batchQuantity = item.dishBatchEntity.quantity
    val unitPrice = calculateBatchUnitPrice(item.dishBatchEntity.basePriceKopecks,
        item.appliedDiscountPercent)
    val totalText = when {unitPrice == null -> "Итого: недоступно - цена не задана или некорректна"
    quantity !in 1..batchQuantity -> "Итого: укажите количество"
    else -> {val total = java.math.BigDecimal.valueOf(unitPrice, 2)
        .multiply(java.math.BigDecimal.valueOf(quantity.toLong())).toPlainString()
        .replace('.', ',')
    "Итого: $total Р"}}

    AlertDialog(
        onDismissRequest = dismissWhenIdle,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Продажа", modifier = Modifier.weight(1f))
                IconButton(onClick = dismissWhenIdle, enabled = !isSelling) {
                    Icon(Icons.Filled.Close, contentDescription = "Закрыть")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Блюдо: ${item.dishName}, осталось: $batchQuantity")
                Text(text = formatBatchPrice(item.dishBatchEntity.basePriceKopecks, item.appliedDiscountPercent))
                Text(text = totalText, style = MaterialTheme.typography.titleMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(3)
                            if ((digits.toIntOrNull() ?: 0) <= batchQuantity) {
                                quantityText = digits
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("Количество") },
                        enabled = !isSelling,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    IconButton(
                        onClick = { quantityText = (quantity - 1).coerceAtLeast(0).toString() },
                        enabled = !isSelling && quantity > 0
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Минус один")
                    }
                    IconButton(
                        onClick = { quantityText = (quantity + 1).coerceAtMost(batchQuantity).toString() },
                        enabled = !isSelling && quantity < batchQuantity
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Плюс один")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // Карточка закрывает окно напрямую только после успешной записи.
                    onConfirm(quantity) {}
                },
                enabled = !isSelling && quantity in 1..batchQuantity
            ) {
                Text(if (isSelling) "Сохраняем…" else "Продать")
            }
        },
        dismissButton = {
            TextButton(onClick = dismissWhenIdle, enabled = !isSelling) {
                Text("Отмена")
            }
        }
    )
}

fun formatTime(millis: Long): String {
    val formatterer = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
    return formatterer.format(Date(millis))
}

private fun sampleBatch(
    id: Long,
    decisionType: DecisionType,
    discountPercent: Double?,
    reason: String,
    dishName: String,
    employeeName: String,
    expiresInMs: Long = SAMPLE_LIFETIME
) = BatchUI(
    dishBatchEntity = DishBatchEntity(
        idDishBatch = id,
        idDish = 1,
        idEmployee = 1,
        quantity = 5,
        madeAt = SAMPLE_MADE_AT,
        expiresAt = SAMPLE_MADE_AT + expiresInMs,
        status = Status.ACTIVE,
        basePriceKopecks = 25050L
    ),
    discountDecision = DiscountDecision(decisionType, discountPercent, reason),
    dishName = dishName,
    employeeName = employeeName
)

//@Preview(showBackground = true, widthDp = 360, name = "Три решения")
//@Composable
//private fun DishBatchContentPreview() {
//    KitchinoTheme {
//        DishBatchContent(
//            batches = listOf(
//                sampleBatch(1, DecisionType.NO_ACTION, null, "Срок годности еще не подходит к концу", "Борщ", "Админ"),
//                sampleBatch(2, DecisionType.DISCOUNT, 20.0, "Менее 50% от срока жизни блюда", "Паста Карбонара", "Иван Петров"),
//                sampleBatch(3, DecisionType.WRITE_OFF, null, "Менее 5% от срока жизни блюда", "Салат Цезарь", "Мария Смирнова", expiresInMs = 25 * 60_000L)
//            ),
//            onApply = {},
//            onSell = { _, _ -> },
//            onWriteOff = {}
//        )
//    }
//}
//
//@Preview(showBackground = true, widthDp = 360, name = "Пустой список")
//@Composable
//private fun DishBatchEmptyPreview() {
//    KitchinoTheme {
//        DishBatchContent(
//            batches = emptyList(),
//            onApply = {},
//            onSell = { _, _ -> },
//            onWriteOff = {}
//        )
//    }
//}