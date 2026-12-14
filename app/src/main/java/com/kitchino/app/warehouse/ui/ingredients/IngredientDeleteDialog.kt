package com.kitchino.app.warehouse.ui.ingredients

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.warehouse.domain.IngredientDeleteResult
import com.kitchino.app.warehouse.domain.formatQuantity

const val DELETE_INGREDIENT_LABEL = "Удалить ингредиент"

data class DeleteIngredientDialogState(
    val name: String,
    val unit: String,
    val stock: Double,
    val isDeleting: Boolean,
    val errorMessage: String?
)

fun ingredientDeleteMessage(result: IngredientDeleteResult): String {
    return when (result) {
        IngredientDeleteResult.Deleted -> "Ингредиент удалён"
        is IngredientDeleteResult.UsedInRecipes ->
            "Входит в рецепты: " + result.dishNames.joinToString(", ") + " — удалить нельзя"
        is IngredientDeleteResult.Failed -> result.message
    }
}

@Composable
fun DeleteIngredientDialog(
    state: DeleteIngredientDialogState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Удалить ингредиент?",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ингредиент: ${state.name}",
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Остаток на складе: " + formatQuantity(state.stock, state.unit),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Партии и записи в истории списаний по этому ингредиенту " +
                            "тоже удалятся. Отменить действие нельзя.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.errorMessage != null) {
                    Text(
                        text = state.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !state.isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(if (state.isDeleting) "Удаляем..." else "Удалить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = MaterialTheme.colorScheme.primary)
            }
        }
    )
}
