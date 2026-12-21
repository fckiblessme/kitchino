package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextRulesTest {

    private fun draft(
        name: String = "Борщ",
        description: String = "",
        steps: List<RecipeStepDraft> = listOf(RecipeStepDraft("Нарезать овощи"))
    ) = RecipeDraft(
        id = 0L,
        attributes = RecipeAttributes(
            dishName = name,
            description = description,
            category = "Супы",
            cookingTechnology = "Варка"
        ),
        composition = listOf(RecipeCompositionDraft(1L, 200.0)),
        steps = steps
    )

    @Test
    fun ingredientNames() {
        assertFalse(isValidIngredientName("33333333"))
        assertFalse(isValidIngredientName("!!!!!!!!!!!"))
        assertFalse(isValidIngredientName("Название ???< > <: \" ~! @#$+ _??"))
        assertFalse(isValidIngredientName("А"))
        assertTrue(isValidIngredientName("Соль"))
        assertTrue(isValidIngredientName("Яйцо С1"))
        assertTrue(isValidIngredientName("Томат-паста"))
        assertTrue(isValidIngredientName("Перец чёрный молотый"))
        assertTrue(isValidIngredientName("А".repeat(60)))
        assertFalse(isValidIngredientName("А".repeat(61)))
        assertTrue(isValidIngredientName("Соль (морская)"))
        assertTrue(isValidIngredientName("Салат «Оливье»"))
        assertTrue(isValidIngredientName("Томат; паста"))
        assertTrue(isValidIngredientName("Масло: сливочное"))
    }

    @Test
    fun recipeNamesAndDescriptions() {
        assertTrue(isValidRecipeName("Борщ"))
        assertFalse(isValidRecipeName("Название !!!"))
        assertTrue(isValidRecipeName("А".repeat(80)))
        assertFalse(isValidRecipeName("А".repeat(81)))
        assertTrue(isValidRecipeDescription(""))
        assertTrue(isValidRecipeDescription("   "))
        assertFalse(isValidRecipeDescription("!     !"))
        assertTrue(isValidRecipeDescription("Вкусный суп."))
        assertTrue(isValidRecipeDescription("Подавать с хлебом — вкусно."))
        assertFalse(isValidRecipeDescription("Подавать с хлебом!"))
    }

    @Test
    fun steps() {
        assertFalse(isValidRecipeStep(" @"))
        assertFalse(isValidRecipeStep("!!!"))
        assertFalse(isValidRecipeStep("2222"))
        assertFalse(isValidRecipeStep("ew"))
        assertTrue(isValidRecipeStep("Нарезать овощи"))
        assertTrue(isValidRecipeStep("Варить 20 минут"))
        assertFalse(isValidRecipeStep(" "))
    }

    @Test
    fun validator() {
        assertNull(validateDraft(draft()))
        assertEquals(RecipeValidationError.EMPTY_NAME, validateDraft(draft(name = "")))
        assertEquals(RecipeValidationError.INVALID_NAME, validateDraft(draft(name = "33333333")))
        assertEquals(
            RecipeValidationError.INVALID_DESCRIPTION,
            validateDraft(draft(description = "!     !"))
        )
        assertEquals(
            RecipeValidationError.INVALID_STEP,
            validateDraft(draft(steps = listOf(RecipeStepDraft("ew"))))
        )
        assertEquals(
            RecipeValidationError.INVALID_STEP,
            validateDraft(draft(steps = listOf(RecipeStepDraft("2222"))))
        )
        assertEquals(
            RecipeValidationError.NO_STEPS,
            validateDraft(draft(steps = listOf(RecipeStepDraft(" "))))
        )
        assertNull(
            validateDraft(
                draft(steps = listOf(RecipeStepDraft(""), RecipeStepDraft("Варить 20 минут")))
            )
        )
        assertNull(
            validateDraft(
                draft(steps = List(MAX_RECIPE_STEPS) { RecipeStepDraft("Варить 20 минут") })
            )
        )
        assertEquals(
            RecipeValidationError.TOO_MANY_STEPS,
            validateDraft(
                draft(steps = List(MAX_RECIPE_STEPS + 1) { RecipeStepDraft("Варить 20 минут") })
            )
        )
        assertNull(validateDraft(draft(description = "Вкусный суп.")))
    }
}