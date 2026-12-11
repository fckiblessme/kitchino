package com.kitchino.app.warehouse.ui.ingredients

import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.kitchino.app.ui.theme.StartScreenColor
import com.kitchino.app.warehouse.domain.IngredientForecast
import com.kitchino.app.warehouse.domain.formatQuantity
import com.kitchino.app.warehouse.domain.maxStockFor

@Composable
fun IngredientsScreen(
    uiState: IngredientsUiState,
    viewModel: IngredientsViewModel
) {
    val supplyState by viewModel.supplyState.collectAsState()
    val context = LocalContext.current
    var ingredientToSupply by remember { mutableStateOf<IngredientForecast?>(null) }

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
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(uiState.forecasts) { forecast ->
                            IngredientCard(
                                forecast = forecast,
                                onSupplyClick = { ingredientToSupply = forecast }
                            )
                        }
                    }
                }
            }
        }
    }

    ingredientToSupply?.let { forecast ->
        SupplyDialog(
            forecast = forecast,
            isSupplying = supplyState.isSupplying,
            errorMessage = supplyState.error,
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
}

@Composable
private fun IngredientCard(
    forecast: IngredientForecast,
    onSupplyClick: () -> Unit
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
        }
    }
}

@Composable
private fun SupplyDialog(
    forecast: IngredientForecast,
    isSupplying: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, expirationDays: Int) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull() ?: 0.0
    val days = daysText.toIntOrNull() ?: 0
    val maxStock = maxStockFor(forecast.unit)
    val available = (maxStock - forecast.currentStock).coerceAtLeast(0.0)
    val overLimit = amount > available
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
                    color = if (overLimit || available <= 0.0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        amountText = input.filter { it.isDigit() || it == '.' || it == ',' }
                            .replace(',', '.')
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
                        daysText = input.filter { it.isDigit() }.take(4)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Срок годности (дней)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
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
                        !overLimit && available > 0.0,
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