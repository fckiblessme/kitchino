package com.kitchino.app.warehouse.data.repository

import com.kitchino.app.warehouse.data.dao.ConsumptionLogDao
import com.kitchino.app.warehouse.data.dao.DailyConsumption
import com.kitchino.app.warehouse.data.dao.IngredientBatchDao
import com.kitchino.app.warehouse.data.dao.IngredientCategoryDao
import com.kitchino.app.warehouse.data.dao.IngredientDao
import com.kitchino.app.warehouse.data.dao.RecipeDao
import com.kitchino.app.warehouse.data.entity.ConsumptionLogEntity
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity
import com.kitchino.app.warehouse.data.entity.IngredientCategoryEntity
import com.kitchino.app.warehouse.data.entity.IngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import kotlinx.coroutines.flow.Flow
import com.kitchino.app.warehouse.data.dao.ReferenceDao
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity
import com.kitchino.app.warehouse.data.dao.HistoryRow
import com.kitchino.app.warehouse.domain.earliestUsableExpiration
import com.kitchino.app.warehouse.domain.usableBatches
import com.kitchino.app.warehouse.domain.usableStock

class WarehouseRepository(
    private val ingredientDao: IngredientDao,
    private val ingredientBatchDao: IngredientBatchDao,
    private val recipeDao: RecipeDao,
    private val consumptionLogDao: ConsumptionLogDao,
    private val referenceDao: ReferenceDao,
    private val ingredientCategoryDao: IngredientCategoryDao
){
    // Список всех ингредиентов
    fun observeAllIngredients(): Flow<List<IngredientEntity>> {
        return ingredientDao.getAllIngredients()
    }
    // Получение ингредиента по идентификатору
    suspend fun getIngredientById(ingredientId:Long):IngredientEntity?{
        return ingredientDao.getIngredientById(ingredientId)
    }

    suspend fun getAllIngredients(): List<IngredientEntity> {
        return ingredientDao.getAllIngredientsOnce()
    }
    // Получение списка ингредиентов по их идентификаторам
    suspend fun getIngredientsByIds(ids:List<Long>): List<IngredientEntity>{
        return ingredientDao.getIngredientsByIds(ids)
    }
    // Вставка нового ингредиента
    suspend fun insertIngredient(ingredient: IngredientEntity): Long {
        return ingredientDao.insertNewIngredient(ingredient)
    }
    // Вставка списка ингредиентов
    suspend fun insertAllIngredients(ingredients: List<IngredientEntity>): Unit {
        ingredientDao.insertAllIngredients(ingredients)
    }
    // Обновление существующего ингредиента
    suspend fun updateIngredient(ingredient: IngredientEntity): Unit {
        ingredientDao.updateExistingIngredient(ingredient)
    }
    // Удаление ингредиентов
    suspend fun deleteIngredient(ingredient: IngredientEntity): Unit {
        ingredientDao.deleteIngredient(ingredient)
    }


    // Вставка новой партии ингредиентов
    suspend fun insertBatch(batch: IngredientBatchEntity): Long {
        return ingredientBatchDao.insertNewBatch(batch)
    }
    // Вставка списка партий продуктов
    suspend fun insertAllBatches(batches: List<IngredientBatchEntity>): Unit {
        ingredientBatchDao.insertAllBatches(batches)
    }
    suspend fun getAvailableBatches(ingredientId: Long): List<IngredientBatchEntity> {
        val batches = ingredientBatchDao.getAllBatches(ingredientId)
        return usableBatches(batches, System.currentTimeMillis())
    }
    suspend fun getTotalStock(ingredientId: Long): Double {
        val batches = ingredientBatchDao.getAllBatches(ingredientId)
        return usableStock(batches, System.currentTimeMillis())
    }
    suspend fun getEarliestExpiration(ingredientId: Long): Long? {
        val batches = ingredientBatchDao.getAllBatches(ingredientId)
        return earliestUsableExpiration(batches, System.currentTimeMillis())
    }
    fun observeConsumptionHistory(): Flow<List<HistoryRow>> {
        return consumptionLogDao.observeHistory()
    }

    // Уменьшение объема партии продукта
    suspend fun decreaseBatchVolume(batchId: Long, amount: Double): Unit {
        ingredientBatchDao.decreaseBatchVolume(batchId, amount)
    }

    // Список всех рецептов
    fun observeAllRecipes(): Flow<List<RecipeEntity>> {
        return recipeDao.getAllRecipes()
    }

    suspend fun getAllRecipesOnce(): List<RecipeEntity> {
        return recipeDao.getAllRecipesOnce()
    }
    // Получение рецепта по идентификатору
    suspend fun getRecipeById(recipeId: Long): RecipeEntity? {
        return recipeDao.getRecipeById(recipeId)
    }
    // Получение состава рецепта
    suspend fun getRecipeComposition(recipeId: Long): List<RecipeIngredientEntity> {
        return recipeDao.getRecipeComposition(recipeId)
    }
    // Вставка нового рецепта
    suspend fun insertRecipe(recipe: RecipeEntity): Long {
        return recipeDao.insertNewRecipe(recipe)
    }
    // Вставка состава рецепта
    suspend fun insertRecipeComposition(items: List<RecipeIngredientEntity>): Unit {
        recipeDao.insertRecipeComposition(items)
    }
    // Обновление рецепта
    suspend fun updateRecipe(recipe: RecipeEntity): Unit {
        recipeDao.updateExistingRecipe(recipe)
    }
    // Удаление состава рецепта
    suspend fun clearRecipeComposition(recipeId: Long): Unit {
        recipeDao.clearRecipeComposition(recipeId)
    }
    // Удаление рецепта
    suspend fun deleteRecipe(recipeId: Long): Unit {
        recipeDao.deleteRecipe(recipeId)
    }

    // Вставка записи в журнал списаний
    suspend fun insertConsumptionLog(log: ConsumptionLogEntity): Unit {
        consumptionLogDao.insertNewLog(log)
    }
    // Дневное потребление по указанному рецепту
    suspend fun getDailyConsumption(ingredientId: Long): List<DailyConsumption> {
        return consumptionLogDao.getDailyConsumption(ingredientId)
    }
    // Дневное потребление по указанному рецепту с конкретной даты
    suspend fun getDailyConsumptionSince(
        ingredientId: Long,
        sinceMillis: Long
    ): List<DailyConsumption> {
        return consumptionLogDao.getDailyConsumptionSince(ingredientId, sinceMillis)
    }
    suspend fun getFirstConsumptionDay(ingredientId: Long): Long? {
        return consumptionLogDao.getFirstConsumptionDay(ingredientId)
    }


    fun observeDishTypes(): Flow<List<String>> {
        return referenceDao.observeDishTypes()
    }
    fun observeCookingTechnologies(): Flow<List<String>> {
        return referenceDao.observeCookingTechnologies()
    }
    suspend fun technologiesForDishType(dishType: String): List<String> {
        return referenceDao.technologiesForDishType(dishType)
    }
    suspend fun dishTypeExists(name: String): Boolean {
        return referenceDao.dishTypeExists(name)
    }
    suspend fun technologyExists(name: String): Boolean {
        return referenceDao.technologyExists(name)
    }
    suspend fun isTechnologyAllowed(dishType: String, technology: String): Boolean {
        return referenceDao.isTechnologyAllowed(dishType, technology)
    }
    fun observeIngredientCategories(): Flow<List<String>> {
        return ingredientDao.observeCategories()
    }

    fun observeIngredientCategoryShelfLife(): Flow<List<IngredientCategoryEntity>> {
        return ingredientCategoryDao.observeAll()
    }

    suspend fun getShelfLifeDaysForCategory(category: String): Int {
        val name = category.trim()
        if (name.isEmpty()) return IngredientCategoryEntity.DEFAULT_SHELF_LIFE_DAYS
        return IngredientCategoryEntity.shelfLifeDaysFor(name, ingredientCategoryDao.getAllOnce())
    }

    fun observeIngredientSubcategories(): Flow<List<String>> {
        return ingredientDao.observeSubcategories()
    }
    suspend fun getRecipeSteps(recipeId: Long): List<RecipeStepEntity> {
        return recipeDao.getRecipeSteps(recipeId)
    }
    suspend fun setRecipeSteps(recipeId: Long, steps: List<String>) {
        recipeDao.clearRecipeSteps(recipeId)
        if (steps.isNotEmpty()) {
            recipeDao.insertRecipeSteps(
                steps.mapIndexed { index, text ->
                    RecipeStepEntity(
                        idRecipe = recipeId,
                        stepNumber = index + 1,
                        text = text.trim()
                    )
                }
            )
        }
    }



    suspend fun updateRecipePrice(recipeId: Long, priceKopecks: Long){
        require(priceKopecks > 0) {
            "Цена должна быть больше нуля"
        }
        val updated = recipeDao.updateRecipePrice(recipeId, priceKopecks)
        check(updated == 1){
            "Блюдо не найдено"
        }
    }

}