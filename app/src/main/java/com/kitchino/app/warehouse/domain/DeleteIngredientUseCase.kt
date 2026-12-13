package com.kitchino.app.warehouse.domain

import android.database.SQLException
import android.util.Log
import androidx.room.withTransaction
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.data.AppDatabase

sealed class IngredientDeleteResult {
    object Deleted : IngredientDeleteResult()
    data class UsedInRecipes(val dishNames: List<String>) : IngredientDeleteResult()
    data class Failed(val message: String) : IngredientDeleteResult()
}

class DeleteIngredientUseCase(
    private val database: AppDatabase,
    private val employeeApi: EmployeeApi? = null,
    private val auditApi: AuditApi? = null
) {

    suspend fun execute(ingredientId: Long): IngredientDeleteResult {
        val ingredientDao = database.returnIngredientDao()
        val ingredient = ingredientDao.getIngredientById(ingredientId)
            ?: return IngredientDeleteResult.Failed("Ингредиент не найден")
        val dishNames = database.returnRecipeDao().dishNamesUsingIngredient(ingredientId)
        if (dishNames.isNotEmpty()) {
            return IngredientDeleteResult.UsedInRecipes(dishNames)
        }
        return try {
            database.withTransaction {
                database.returnConsumptionLogDao().deleteLogsForIngredient(ingredientId)
                database.returnIngredientBatchDao().deleteBatchesForIngredient(ingredientId)
                ingredientDao.deleteIngredient(ingredient)
            }
            logAudit("DELETE_INGREDIENT", "Удалён ингредиент #$ingredientId «${ingredient.name}»")
            IngredientDeleteResult.Deleted
        } catch (e: SQLException) {
            Log.e("WarehouseDiag", "Ингредиент не удалён: ${e.message}")
            IngredientDeleteResult.Failed(e.message ?: "Не удалось удалить ингредиент")
        }
    }

    private suspend fun logAudit(action: String, payload: String) {
        val audit = auditApi ?: return
        val actorId = employeeApi?.getCurrentEmployeeId() ?: -1L
        try {
            audit.logAction(actorId, action, payload)
        } catch (e: SQLException) {
            Log.e("WarehouseDiag", "Аудит не записан: ${e.message}")
        }
    }
}
