package com.kitchino.app.warehouse.data.seed

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.warehouse.data.RecipeImages
import com.kitchino.app.warehouse.data.dao.IngredientDao
import com.kitchino.app.warehouse.data.dao.RecipeDao
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity
import com.kitchino.app.warehouse.data.entity.IngredientCategoryEntity
import com.kitchino.app.warehouse.data.entity.IngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

private const val TAG = "RecipeSeed"
private const val SEED_ASSET = "seed/recipes.json"
private const val IMAGE_ASSET_DIR = "recipe_images/"
private const val MILLIS_PER_DAY = 86_400_000L
private const val DEFAULT_SUPPLY_PRICE = 0.0
private const val EMPTY_VOLUME = 0.0

data class SeedReport(
    val insertedIngredients: Int = 0,
    val refreshedIngredients: Int = 0,
    val insertedRecipes: Int = 0,
    val insertedBatches: Int = 0,
    val installedImages: Int = 0,
    val missingImages: Int = 0,
    val skippedRecipes: List<String> = emptyList(),
    val error: String? = null
) {
    fun summary(): String {
        if (error != null) return "Сид не загружен: $error"
        val skipped = if (skippedRecipes.isEmpty()) "" else ", пропущено ${skippedRecipes.size}"
        val refreshed = if (refreshedIngredients == 0) "" else ", дополнено $refreshedIngredients"
        return "Сид: +$insertedIngredients ингредиентов$refreshed, +$insertedRecipes рецептов, " +
                "+$insertedBatches партий, установлено фото $installedImages$skipped"
    }
}

class RecipeSeeder(
    private val context: Context,
    private val database: AppDatabase
) {

    suspend fun seedMissing(assetPath: String = SEED_ASSET): SeedReport = withContext(Dispatchers.IO) {
        try {
            val raw = context.assets.open(assetPath).bufferedReader().use { it.readText() }
            val data = SeedJson.parse(raw)
            if (data.recipes.isEmpty()) {
                SeedReport(error = "файл $assetPath пуст")
            } else {
                database.withTransaction { applySeed(data) }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Не удалось прочитать assets/$assetPath", e)
            SeedReport(error = "assets/$assetPath не найден")
        } catch (e: JSONException) {
            Log.w(TAG, "Некорректный JSON в assets/$assetPath", e)
            SeedReport(error = "assets/$assetPath содержит некорректный JSON")
        }
    }

    private suspend fun applySeed(data: SeedData): SeedReport {
        val counters = SeedCounters()
        val ingredientIds = seedIngredients(data.ingredients, counters)
        val existing = database.returnRecipeDao().getAllRecipesOnce().associateBy { it.dishName }
        for (recipe in data.recipes) {
            seedRecipe(recipe, existing[recipe.dishName], ingredientIds, counters)
        }
        return counters.toReport()
    }

    private suspend fun seedIngredients(
        items: List<SeedIngredient>,
        counters: SeedCounters
    ): Map<String, Long> {
        ensureIngredientCategories(items)
        val dao = database.returnIngredientDao()
        val known = dao.getAllIngredientsOnce().associateBy { it.name }.toMutableMap()
        val ids = HashMap<String, Long>(items.size)
        for (item in items) {
            if (item.name.isEmpty()) continue
            val stored = known[item.name] ?: insertIngredient(item, dao, counters)
            ids[item.name] = stored.idIngredient
            refreshIngredient(stored, item, dao, counters)
            ensureBatch(stored.idIngredient, item, counters)
        }
        return ids
    }

    private suspend fun ensureIngredientCategories(items: List<SeedIngredient>) {
        val dao = database.returnIngredientCategoryDao()
        val names = items
            .map { it.category.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        for (name in names) {
            dao.insertIfMissing(
                IngredientCategoryEntity(
                    name = name,
                    shelfLifeDays = IngredientCategoryEntity.DEFAULT_SHELF_LIFE_DAYS
                )
            )
        }
    }

    private suspend fun insertIngredient(
        item: SeedIngredient,
        dao: IngredientDao,
        counters: SeedCounters
    ): IngredientEntity {
        val entity = IngredientEntity(
            name = item.name,
            unit = item.unit,
            leadTimeDays = item.leadTimeDays,
            category = item.category,
            subcategory = item.subcategory
        )
        val id = dao.insertNewIngredient(entity)
        counters.ingredients += 1
        return entity.copy(idIngredient = id)
    }

    private suspend fun refreshIngredient(
        stored: IngredientEntity,
        item: SeedIngredient,
        dao: IngredientDao,
        counters: SeedCounters
    ) {
        val category = stored.category.ifEmpty { item.category }
        val subcategory = stored.subcategory.ifEmpty { item.subcategory }
        if (category == stored.category && subcategory == stored.subcategory) return
        dao.updateExistingIngredient(stored.copy(category = category, subcategory = subcategory))
        counters.refreshed += 1
    }

    private suspend fun ensureBatch(
        ingredientId: Long,
        item: SeedIngredient,
        counters: SeedCounters
    ) {
        if (item.stock.amount <= EMPTY_VOLUME) return
        val dao = database.returnIngredientBatchDao()
        if (dao.getAllBatches(ingredientId).isNotEmpty()) return
        val now = System.currentTimeMillis()
        dao.insertNewBatch(
            IngredientBatchEntity(
                idIngredient = ingredientId,
                initialVolume = item.stock.amount,
                remainingVolume = item.stock.amount,
                receivedAt = now,
                expirationDate = now + item.stock.shelfLifeDays * MILLIS_PER_DAY,
                supplyPricePerUnit = DEFAULT_SUPPLY_PRICE
            )
        )
        counters.batches += 1
    }

    private suspend fun seedRecipe(
        seed: SeedRecipe,
        existing: RecipeEntity?,
        ingredientIds: Map<String, Long>,
        counters: SeedCounters
    ) {
        val allowed = database.returnReferenceDao()
            .isTechnologyAllowed(seed.category, seed.cookingTechnology)
        if (!allowed) {
            counters.skipped += seed.dishName
            Log.w(TAG, "Пропущен ${seed.dishName}: недопустимая пара " +
                    "${seed.category} / ${seed.cookingTechnology}")
            return
        }
        val dao = database.returnRecipeDao()
        val recipeId = existing?.idRecipe ?: run {
            val imagePath = installImage(seed.image, counters)
            counters.recipes += 1
            dao.insertNewRecipe(seed.toEntity(imagePath))
        }
        fillComposition(dao, recipeId, seed, ingredientIds)
        fillSteps(dao, recipeId, seed.steps)
    }


    private suspend fun fillComposition(
        dao: RecipeDao,
        recipeId: Long,
        seed: SeedRecipe,
        ingredientIds: Map<String, Long>
    ) {
        if (dao.getRecipeComposition(recipeId).isNotEmpty()) return
        val rows = seed.composition.mapNotNull { component ->
            val ingredientId = ingredientIds[component.ingredient] ?: return@mapNotNull null
            RecipeIngredientEntity(recipeId, ingredientId, component.amountPerUnit)
        }
        if (rows.isEmpty()) return
        dao.insertRecipeComposition(rows)
    }

    private suspend fun fillSteps(dao: RecipeDao, recipeId: Long, steps: List<String>) {
        if (steps.isEmpty() || dao.getRecipeSteps(recipeId).isNotEmpty()) return
        val rows = steps.mapIndexed { index, text ->
            RecipeStepEntity(idRecipe = recipeId, stepNumber = index + 1, text = text)
        }
        dao.insertRecipeSteps(rows)
    }

    private fun installImage(image: String, counters: SeedCounters): String? {
        if (image.isEmpty()) return null
        val installed = RecipeImages.installDefault(context, IMAGE_ASSET_DIR + image)
        if (installed == null) {
            counters.missingImages += 1
            Log.w(TAG, "Нет файла assets/$IMAGE_ASSET_DIR$image")
        } else {
            counters.images += 1
        }
        return installed
    }

    private fun SeedRecipe.toEntity(imagePath: String?): RecipeEntity = RecipeEntity(
        dishName = dishName,
        description = description,
        isReadyMade = isReadyMade,
        category = category,
        cookingTechnology = cookingTechnology,
        priceKopecks = priceKopecks,
        imagePath = imagePath
    )

    private class SeedCounters {
        var ingredients = 0
        var refreshed = 0
        var recipes = 0
        var batches = 0
        var prices = 0
        var images = 0
        var missingImages = 0
        val skipped = mutableListOf<String>()

        fun toReport(): SeedReport = SeedReport(
            insertedIngredients = ingredients,
            refreshedIngredients = refreshed,
            insertedRecipes = recipes,
            insertedBatches = batches,
            installedImages = images,
            missingImages = missingImages,
            skippedRecipes = skipped.toList()
        )
    }
}