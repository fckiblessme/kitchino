package com.kitchino.app.warehouse.domain

data class RecipeAttributes(
    val dishName: String = "",
    val description: String = "",
    val category: String = "",
    val cookingTechnology: String = "",
    val isReadyMade: Boolean = false,
    val priceKopecks: Long? = null,
    val imagePath: String? = null
)


data class RecipeCompositionDraft(
    val ingredientId: Long,
    val amountPerUnit: Double
)


data class RecipeStepDraft(
    val text: String
)


data class RecipeDraft(
    val id: Long,
    val attributes: RecipeAttributes,
    val composition: List<RecipeCompositionDraft>,
    val steps: List<RecipeStepDraft> = emptyList()
)