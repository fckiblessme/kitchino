package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeDraftValidatorTest {

    private fun draft(
        name: String = "Борщ",
        category: String = "Супы",
        technology: String = "Варка",
        composition: List<RecipeCompositionDraft> = listOf(RecipeCompositionDraft(1L, 200.0)),
        steps: List<RecipeStepDraft> = listOf(RecipeStepDraft("Нарезать овощи"))
    ) = RecipeDraft(
        id = 0L,
        attributes = RecipeAttributes(
            dishName = name,
            category = category,
            cookingTechnology = technology
        ),
        composition = composition,
        steps = steps
    )

    @Test
    fun normalCase_validDraft_returnsNull() {
        assertNull(validateDraft(draft()))
    }

    @Test
    fun errorCase_emptyName() {
        assertEquals(RecipeValidationError.EMPTY_NAME, validateDraft(draft(name = "")))
        assertEquals(RecipeValidationError.EMPTY_NAME, validateDraft(draft(name = "   ")))
    }

    @Test
    fun errorCase_missingDishType() {
        assertEquals(
            RecipeValidationError.MISSING_DISH_TYPE,
            validateDraft(draft(category = ""))
        )
    }

    @Test
    fun errorCase_missingTechnology() {
        assertEquals(
            RecipeValidationError.MISSING_TECHNOLOGY,
            validateDraft(draft(technology = ""))
        )
    }

    @Test
    fun errorCase_noIngredients() {
        assertEquals(
            RecipeValidationError.NO_INGREDIENTS,
            validateDraft(draft(composition = emptyList()))
        )
    }

    @Test
    fun errorCase_zeroAmount() {
        assertEquals(
            RecipeValidationError.NON_POSITIVE_AMOUNT,
            validateDraft(
                draft(composition = listOf(RecipeCompositionDraft(1L, 0.0)))
            )
        )
    }

    @Test
    fun errorCase_negativeAmount() {
        assertEquals(
            RecipeValidationError.NON_POSITIVE_AMOUNT,
            validateDraft(
                draft(composition = listOf(RecipeCompositionDraft(1L, -50.0)))
            )
        )
    }

    @Test
    fun errorCase_notANumberAmount() {
        assertEquals(
            RecipeValidationError.NON_POSITIVE_AMOUNT,
            validateDraft(
                draft(composition = listOf(RecipeCompositionDraft(1L, Double.NaN)))
            )
        )
        assertEquals(
            RecipeValidationError.NON_POSITIVE_AMOUNT,
            validateDraft(
                draft(composition = listOf(RecipeCompositionDraft(1L, Double.POSITIVE_INFINITY)))
            )
        )
    }

    @Test
    fun errorCase_duplicateIngredient() {
        assertEquals(
            RecipeValidationError.DUPLICATE_INGREDIENT,
            validateDraft(
                draft(
                    composition = listOf(
                        RecipeCompositionDraft(1L, 200.0),
                        RecipeCompositionDraft(1L, 100.0)
                    )
                )
            )
        )
    }

    @Test
    fun errorCase_allStepsBlank() {
        assertEquals(
            RecipeValidationError.NO_STEPS,
            validateDraft(draft(steps = emptyList()))
        )
        assertEquals(
            RecipeValidationError.NO_STEPS,
            validateDraft(draft(steps = listOf(RecipeStepDraft(" "))))
        )
    }

    @Test
    fun boundaryCase_oneFilledStep_isEnough() {
        val draftWithBlankFirst = draft(
            steps = listOf(RecipeStepDraft(""), RecipeStepDraft("Варить 20 минут"))
        )
        assertNull(validateDraft(draftWithBlankFirst))
    }

    @Test
    fun priorityCase_firstViolationIsReturned() {
        val broken = draft(
            name = "",
            category = "",
            technology = "",
            composition = emptyList(),
            steps = emptyList()
        )
        assertEquals(RecipeValidationError.EMPTY_NAME, validateDraft(broken))
    }

    @Test
    fun boundaryCase_minimalAmountAllowed() {
        assertNull(
            validateDraft(
                draft(composition = listOf(RecipeCompositionDraft(1L, 0.01)))
            )
        )
    }
}