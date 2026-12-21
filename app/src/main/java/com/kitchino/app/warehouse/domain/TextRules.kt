package com.kitchino.app.warehouse.domain

const val MIN_INGREDIENT_NAME_LENGTH = 2
const val MAX_INGREDIENT_NAME_LENGTH = 60
const val MIN_RECIPE_NAME_LENGTH = 2
const val MAX_RECIPE_NAME_LENGTH = 80
const val MAX_RECIPE_DESCRIPTION_LENGTH = 600
const val MAX_RECIPE_STEPS = 40
const val MIN_RECIPE_STEP_LENGTH = 3
const val TEXT_RULES_HINT =
    "допустимы буквы, цифры, пробелы и знаки - . , ( ) « » ' ; : —"

private val TEXT_CHARACTERS = Regex("[\\p{L}\\p{N}\\s.,;:()«»'\\-—]+")
private val LETTER = Regex("\\p{L}")

fun isValidIngredientName(value: String): Boolean {
    return isValidRequiredText(value, MIN_INGREDIENT_NAME_LENGTH, MAX_INGREDIENT_NAME_LENGTH)
}

fun isValidRecipeName(value: String): Boolean {
    return isValidRequiredText(value, MIN_RECIPE_NAME_LENGTH, MAX_RECIPE_NAME_LENGTH)
}

fun isValidRecipeDescription(value: String): Boolean {
    return value.isBlank() || isValidOptionalText(value, MAX_RECIPE_DESCRIPTION_LENGTH)
}

fun isValidRecipeStep(value: String): Boolean {
    val trimmed = value.trim()
    return trimmed.length >= MIN_RECIPE_STEP_LENGTH &&
            isValidOptionalText(value, MAX_RECIPE_DESCRIPTION_LENGTH)
}

private fun isValidRequiredText(value: String, min: Int, max: Int): Boolean {
    val trimmed = value.trim()
    return trimmed.length in min..max && isValidOptionalText(value, max)
}

private fun isValidOptionalText(value: String, max: Int): Boolean {
    val trimmed = value.trim()
    return trimmed.length <= max &&
            LETTER.containsMatchIn(trimmed) &&
            TEXT_CHARACTERS.matches(trimmed)
}