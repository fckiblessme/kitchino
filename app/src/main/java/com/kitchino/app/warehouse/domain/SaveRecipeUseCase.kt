package com.kitchino.app.warehouse.domain

import android.database.SQLException
import android.util.Log
import androidx.room.withTransaction
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.warehouse.data.entity.RecipeEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity
import kotlin.collections.map
import kotlin.math.roundToLong

private const val AMOUNT_SCALE = 1000.0

enum class RecipeValidationError {
    EMPTY_NAME,
    INVALID_NAME,
    INVALID_DESCRIPTION,
    INVALID_STEP,
    MISSING_DISH_TYPE,
    MISSING_TECHNOLOGY,
    NO_INGREDIENTS,
    NON_POSITIVE_AMOUNT,
    DUPLICATE_INGREDIENT,
    UNKNOWN_INGREDIENT,
    UNKNOWN_DISH_TYPE,
    UNKNOWN_TECHNOLOGY,
    TECHNOLOGY_NOT_ALLOWED,
    NO_STEPS,
    TOO_MANY_STEPS,
    DUPLICATE_RECIPE_NAME,
    DUPLICATE_RECIPE
}

sealed interface SaveRecipeResult {

    data class Saved(val recipeId: Long) : SaveRecipeResult

    data class Invalid(val reason: RecipeValidationError) : SaveRecipeResult

    data object NotFound : SaveRecipeResult
}


class SaveRecipeUseCase(
    private val database: AppDatabase,
    private val employeeApi: EmployeeApi? = null,
    private val auditApi: AuditApi? = null
) {

    suspend fun execute(draft: RecipeDraft): SaveRecipeResult {
        val violation = validateDraft(draft)
        if (violation != null) {
            return SaveRecipeResult.Invalid(violation)
        }

        val referenceViolation = validateReference(draft.attributes)
        if (referenceViolation != null) {
            return SaveRecipeResult.Invalid(referenceViolation)
        }

        val unknownIngredient = findUnknownIngredient(draft.composition)
        if (unknownIngredient != null) {
            return SaveRecipeResult.Invalid(RecipeValidationError.UNKNOWN_INGREDIENT)
        }

        val duplicate = findDuplicate(draft)
        if (duplicate != null) {
            return SaveRecipeResult.Invalid(duplicate)
        }

        val savedId: Long? = database.withTransaction {
            val recipeDao = database.returnRecipeDao()
            if (draft.id != 0L && recipeDao.getRecipeById(draft.id) == null) {
                return@withTransaction null
            }

            val entity = RecipeEntity(
                idRecipe = draft.id,
                dishName = draft.attributes.dishName.trim(),
                description = draft.attributes.description.trim(),
                isReadyMade = draft.attributes.isReadyMade,
                category = draft.attributes.category.trim(),
                cookingTechnology = draft.attributes.cookingTechnology.trim(),
                priceKopecks = draft.attributes.priceKopecks,
                imagePath = draft.attributes.imagePath
            )

            val recipeId: Long
            if (draft.id == 0L) {
                recipeId = recipeDao.insertNewRecipe(entity)
            } else {
                recipeDao.updateExistingRecipe(entity)
                recipeId = draft.id
            }

            recipeDao.clearRecipeComposition(recipeId)
            recipeDao.insertRecipeComposition(
                draft.composition.map { item ->
                    RecipeIngredientEntity(
                        idRecipe = recipeId,
                        idIngredient = item.ingredientId,
                        amountPerUnit = item.amountPerUnit
                    )
                }
            )
            recipeDao.clearRecipeSteps(recipeId)
            val stepTexts = draft.steps
                .map { it.text.trim() }
                .filter { it.isNotEmpty() }
            if (stepTexts.isNotEmpty()) {
                recipeDao.insertRecipeSteps(
                    stepTexts.mapIndexed { index, text ->
                        RecipeStepEntity(
                            idRecipe = recipeId,
                            stepNumber = index + 1,
                            text = text
                        )
                    }
                )
            }

            recipeId
        }

        return if (savedId == null) {
            SaveRecipeResult.NotFound
        } else {
            val action = if (draft.id == 0L) "CREATE_RECIPE" else "EDIT_RECIPE"
            logAudit(
                action = action,
                payload = "Рецепт #$savedId «${draft.attributes.dishName.trim()}»: " +
                        "${draft.composition.size} ингредиентов"
            )
            SaveRecipeResult.Saved(savedId)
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

    private suspend fun findDuplicate(draft: RecipeDraft): RecipeValidationError? {
        val recipeDao = database.returnRecipeDao()
        val title = draft.attributes.dishName.trim().lowercase()
        val others = recipeDao.getAllRecipesOnce().filter { it.idRecipe != draft.id }
        if (others.isEmpty()) {
            return null
        }
        if (others.any { it.dishName.trim().lowercase() == title }) {
            return RecipeValidationError.DUPLICATE_RECIPE_NAME
        }
        val draftComposition = draftCompositionSignature(draft.composition)
        val draftSteps = draftStepsSignature(draft.steps)
        for (other in others) {
            if (compositionSignature(recipeDao.getRecipeComposition(other.idRecipe)) != draftComposition) {
                continue
            }
            if (stepsSignature(recipeDao.getRecipeSteps(other.idRecipe)) != draftSteps) {
                continue
            }
            return RecipeValidationError.DUPLICATE_RECIPE
        }
        return null
    }

    private fun compositionSignature(rows: List<RecipeIngredientEntity>): List<Pair<Long, Long>> {
        return rows
            .map { row -> row.idIngredient to amountKey(row.amountPerUnit) }
            .sortedBy { pair -> pair.first }
    }

    private fun draftCompositionSignature(rows: List<RecipeCompositionDraft>): List<Pair<Long, Long>> {
        return rows
            .map { row -> row.ingredientId to amountKey(row.amountPerUnit) }
            .sortedBy { pair -> pair.first }
    }

    private fun stepsSignature(rows: List<RecipeStepEntity>): List<String> {
        return rows.sortedBy { it.stepNumber }.map { it.text.trim() }
    }

    private fun draftStepsSignature(rows: List<RecipeStepDraft>): List<String> {
        return rows.map { it.text.trim() }.filter { it.isNotEmpty() }
    }

    private fun amountKey(amount: Double): Long = (amount * AMOUNT_SCALE).roundToLong()

    private suspend fun validateReference(attributes: RecipeAttributes): RecipeValidationError? {
        val dishType = attributes.category.trim()
        val technology = attributes.cookingTechnology.trim()
        val referenceDao = database.returnReferenceDao()
        if (dishType.isNotEmpty() && !referenceDao.dishTypeExists(dishType)) {
            return RecipeValidationError.UNKNOWN_DISH_TYPE
        }
        if (technology.isNotEmpty()) {
            if (!referenceDao.technologyExists(technology)) {
                return RecipeValidationError.UNKNOWN_TECHNOLOGY
            }
            if (dishType.isNotEmpty() &&
                !referenceDao.isTechnologyAllowed(dishType, technology)
            ) {
                return RecipeValidationError.TECHNOLOGY_NOT_ALLOWED
            }
        }
        return null
    }

    private suspend fun findUnknownIngredient(
        composition: List<RecipeCompositionDraft>
    ): Long? {
        val known = database.returnIngredientDao()
            .getIngredientsByIds(composition.map { it.ingredientId })
            .map { it.idIngredient }
            .toSet()
        return composition
            .map { it.ingredientId }
            .firstOrNull { it !in known }
    }
}