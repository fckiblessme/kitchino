package com.kitchino.app.warehouse.domain

import android.database.SQLException
import android.util.Log
import androidx.room.withTransaction
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.data.AppDatabase


class DeleteRecipeUseCase(
    private val database: AppDatabase,
    private val employeeApi: EmployeeApi? = null,
    private val auditApi: AuditApi? = null
) {

    suspend fun execute(recipeId: Long): Boolean {
        val dishName = database.returnRecipeDao().getRecipeById(recipeId)?.dishName
        val deleted = database.withTransaction {
            val recipeDao = database.returnRecipeDao()
            if (recipeDao.getRecipeById(recipeId) == null) {
                return@withTransaction false
            }
            recipeDao.clearRecipeComposition(recipeId)
            recipeDao.deleteRecipe(recipeId)
            true
        }
        if (deleted) {
            logAudit(
                action = "DELETE_RECIPE",
                payload = "Удалён рецепт #$recipeId" + (dishName?.let { " «$it»" } ?: "")
            )
        }
        return deleted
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