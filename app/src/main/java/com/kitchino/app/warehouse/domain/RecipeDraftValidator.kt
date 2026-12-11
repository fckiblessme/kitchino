package com.kitchino.app.warehouse.domain


fun validateDraft(draft: RecipeDraft): RecipeValidationError? {
    if (draft.attributes.dishName.isBlank()) {
        return RecipeValidationError.EMPTY_NAME
    }
    if (draft.attributes.category.isBlank()) {
        return RecipeValidationError.MISSING_DISH_TYPE
    }
    if (draft.attributes.cookingTechnology.isBlank()) {
        return RecipeValidationError.MISSING_TECHNOLOGY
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
    return null
}