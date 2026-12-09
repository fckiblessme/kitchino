package com.kitchino.app.warehouse.ui.recipes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipePriceInputTest {
    @Test
    fun `blank price is absent not zero`() {
        listOf("", "  ").forEach {
            assertEquals(RecipePriceInput.Valid(null), parseRecipePrice(it))
        }
    }

    @Test
    fun `rubles convert to exact kopecks`() {
        mapOf("250" to 25000L, "250,50" to 25050L, "250.50" to 25050L,
            " 0,01 " to 1L, "1,1" to 110L).forEach { (text, expected) ->
            assertEquals(RecipePriceInput.Valid(expected), parseRecipePrice(text))
        }
    }

    @Test
    fun `invalid input is rejected`() {
        listOf("0", "0,00", "-1", "250,555", "abc", "1e2", "1,", "1.2.3",
            "NaN", "1 000", "1,2.3").forEach {
            assertTrue(it, parseRecipePrice(it) is RecipePriceInput.Invalid)
        }
    }

    @Test
    fun `long boundary is checked without rounding or overflow`() {
        assertEquals(RecipePriceInput.Valid(Long.MAX_VALUE),
            parseRecipePrice("92233720368547758,07"))
        assertEquals(RecipePriceInput.Invalid("Слишком большая цена"),
            parseRecipePrice("92233720368547758,08"))
    }
}
