package com.kitchino.app.warehouse.ui.recipes

import java.math.BigDecimal

internal sealed interface RecipePriceInput {
    data class Valid(val kopecks: Long?) : RecipePriceInput
    data class Invalid(val message: String) : RecipePriceInput
}

// Пустой ввод снимает цену; дробь переводится в копейки без округления.
internal fun parseRecipePrice(text: String): RecipePriceInput {
    val normalized = text.trim().replace(',', '.')
    if (normalized.isEmpty()) return RecipePriceInput.Valid(null)
    if (!Regex("[0-9]+([.][0-9]{1,2})?").matches(normalized)) {
        return RecipePriceInput.Invalid("Введите цену, например 250,50")
    }
    val kopecks = try {
        BigDecimal(normalized).movePointRight(2).longValueExact()
    } catch (e: ArithmeticException) {
        return RecipePriceInput.Invalid("Слишком большая цена")
    }
    if (kopecks <= 0) {
        return RecipePriceInput.Invalid("Цена должна быть больше нуля")
    }
    return RecipePriceInput.Valid(kopecks)
}
