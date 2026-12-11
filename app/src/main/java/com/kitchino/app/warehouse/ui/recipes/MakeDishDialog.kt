package com.kitchino.app.warehouse.ui.recipes

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.core.contracts.ConsumeResult

@Composable
fun MakeDishDialog(
    recipeId: Long,
    recipeName: String,
    viewModel: MakeDishViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var quantityText by remember(recipeId) { mutableStateOf("1") }

    LaunchedEffect(recipeId) {
        viewModel.selectRecipe(recipeId)
        viewModel.setBatchSize(1)
    }

    val quantity = quantityText.toIntOrNull() ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Приготовить блюдо",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Блюдо: $recipeName",
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Укажите количество порций",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "За один раз можно приготовить не более $MAX_BATCH_SIZE порций",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(3)
                            quantityText = digits
                            viewModel.setBatchSize(digits.toIntOrNull() ?: 1)
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("Порций") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = quantity > MAX_BATCH_SIZE
                    )
                    IconButton(
                        onClick = {
                            val newValue = (quantity - 1).coerceAtLeast(1)
                            quantityText = newValue.toString()
                            viewModel.setBatchSize(newValue)
                        },
                        enabled = quantity > 1
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Минус один")
                    }
                    IconButton(
                        onClick = {
                            val newValue = (quantity + 1).coerceAtMost(MAX_BATCH_SIZE)
                            quantityText = newValue.toString()
                            viewModel.setBatchSize(newValue)
                        },
                        enabled = quantity < MAX_BATCH_SIZE
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Плюс один")
                    }
                }

                if (quantity > MAX_BATCH_SIZE) {
                    Text(
                        text = "Больше $MAX_BATCH_SIZE порций за раз приготовить нельзя",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }

                when (val result = state.result) {
                    null -> Unit
                    is ConsumeResult.Success -> Unit
                    is ConsumeResult.NotPermitted -> {
                        Text(
                            text = "Недостаточно прав для приготовления блюда",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    is ConsumeResult.RecipeNotFound -> {
                        Text("Рецепт не найден.", color = MaterialTheme.colorScheme.error)
                    }
                    is ConsumeResult.InsufficientStock -> {
                        Text(
                            text = "Не хватает ингредиентов:",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                        result.missing.forEach { missing ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "• ${missing.name}",
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "не хватает ${missing.missingAmount} ${missing.unit}",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    is ConsumeResult.DishLimitReached -> {
                        val available = (result.limitPortions - result.currentPortions)
                            .coerceAtLeast(0)
                        Text(
                            text = if (result.perDay) {
                                "За сутки уже приготовлено ${result.currentPortions} порций " +
                                        "из ${result.limitPortions}. Можно ещё $available."
                            } else {
                                "На раздаче уже ${result.currentPortions} порций " +
                                        "из ${result.limitPortions}. Можно приготовить ещё $available."
                            },
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.makeDish { result ->
                        if (result is ConsumeResult.Success) {
                            Toast.makeText(
                                context,
                                "Блюдо приготовлено",
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        } else {
                            Toast.makeText(
                                context,
                                errorToastText(result),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                enabled = state.selectedRecipeId != null && !state.isSubmitting &&
                        quantity in 1..MAX_BATCH_SIZE,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(if (state.isSubmitting) "Готовим..." else "Приготовить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
            }
        }
    )
}

private fun errorToastText(result: ConsumeResult): String {
    return when (result) {
        is ConsumeResult.Success -> "Блюдо приготовлено"
        is ConsumeResult.NotPermitted -> "Недостаточно прав для приготовления"
        is ConsumeResult.RecipeNotFound -> "Рецепт не найден"
        is ConsumeResult.InsufficientStock -> "Недостаточно ингредиентов на складе"
        is ConsumeResult.DishLimitReached -> "Предел количества порций этого блюда"
    }
}