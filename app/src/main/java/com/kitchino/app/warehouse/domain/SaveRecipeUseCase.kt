package com.kitchino.app.warehouse.domain

import androidx.room.withTransaction
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.warehouse.data.entity.RecipeEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity
import kotlin.collections.all
import kotlin.collections.map


enum class RecipeValidationError {
    EMPTY_NAME,
    NO_INGREDIENTS,
    NON_POSITIVE_AMOUNT,
    DUPLICATE_INGREDIENT,
    UNKNOWN_INGREDIENT,
    UNKNOWN_DISH_TYPE,
    UNKNOWN_TECHNOLOGY,
    TECHNOLOGY_NOT_ALLOWED,
    NO_STEPS
}

sealed interface SaveRecipeResult {

    data class Saved(val recipeId: Long) : SaveRecipeResult

    data class Invalid(val reason: RecipeValidationError) : SaveRecipeResult

    data object NotFound : SaveRecipeResult
}


class SaveRecipeUseCase(private val database: AppDatabase) {

    suspend fun execute(draft: RecipeDraft): SaveRecipeResult {
        val violation = validate(draft)
        if (violation != null) {
            return SaveRecipeResult.Invalid(violation)
        }

        val unknownIngredient = findUnknownIngredient(draft.composition)
        if (unknownIngredient != null) {
            return SaveRecipeResult.Invalid(RecipeValidationError.UNKNOWN_INGREDIENT)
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
                priceKopecks = draft.attributes.priceKopecks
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
            SaveRecipeResult.Saved(savedId)
        }
    }

    private suspend fun validate(draft: RecipeDraft): RecipeValidationError? {
        if (draft.attributes.dishName.isBlank()) {
            return RecipeValidationError.EMPTY_NAME
        }
        if (draft.composition.isEmpty()) {
            return RecipeValidationError.NO_INGREDIENTS
        }
        val badAmount = draft.composition.any { item ->
            !item.amountPerUnit.isFinite() || item.amountPerUnit <= 0.0
        }
        if (badAmount) {
            return RecipeValidationError.NON_POSITIVE_AMOUNT
        }
        val ids = draft.composition.map { it.ingredientId }
        if (ids.distinct().size != ids.size) {
            return RecipeValidationError.DUPLICATE_INGREDIENT
        }
        if (draft.steps.all { it.text.isBlank() }) {
            return RecipeValidationError.NO_STEPS
        }

        return validateReference(draft.attributes)
    }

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