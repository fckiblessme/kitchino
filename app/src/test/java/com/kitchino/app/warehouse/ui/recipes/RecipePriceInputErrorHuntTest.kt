package com.kitchino.app.warehouse.ui.recipes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipePriceInputErrorHuntTest {

    @Test
    fun leadingZeros_areAccepted() {
        assertEquals(RecipePriceInput.Valid(110L), parseRecipePrice("001,10"))
        assertEquals(RecipePriceInput.Valid(1L), parseRecipePrice("000,01"))
    }

    @Test
    fun trailingZeroes_areAccepted() {
        assertEquals(RecipePriceInput.Valid(110L), parseRecipePrice("1,100"))
    }

    @Test
    fun negativeZero_isRejected() {
        assertTrue(parseRecipePrice("-0") is RecipePriceInput.Invalid)
        assertTrue(parseRecipePrice("-0,00") is RecipePriceInput.Invalid)
    }

    @Test
    fun overflowByOneKopeck_isRejected() {
        assertTrue(parseRecipePrice("92233720368547758,08") is RecipePriceInput.Invalid)
    }

    @Test
    fun extremelyLongInput_isRejected() {
        val long = "9".repeat(100)
        assertTrue(parseRecipePrice(long) is RecipePriceInput.Invalid)
    }

    @Test
    fun unicodeDigits_areNotSilentlyParsed() {
        assertTrue(parseRecipePrice("٢٥٠") is RecipePriceInput.Invalid)
    }
}