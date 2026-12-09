package com.kitchino.app.warehouse.domain

import androidx.room.withTransaction
import com.kitchino.app.data.AppDatabase


class DeleteRecipeUseCase(private val database: AppDatabase) {

    suspend fun execute(recipeId: Long): Boolean {
        return database.withTransaction {
            val recipeDao = database.returnRecipeDao()
            if (recipeDao.getRecipeById(recipeId) == null) {
                return@withTransaction false
            }
            recipeDao.clearRecipeComposition(recipeId)
            recipeDao.deleteRecipe(recipeId)
            true
        }
    }
}