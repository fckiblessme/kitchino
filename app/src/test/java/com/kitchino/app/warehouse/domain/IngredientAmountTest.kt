package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class IngredientAmountTest {

    @Test
    fun maxStock_gramUnit_isHundredKilograms() {
        assertEquals(100_000.0, maxStockFor("г"), 0.001)
        assertEquals(100_000.0, maxStockFor("гр"), 0.001)
        assertEquals(100_000.0, maxStockFor("грамм"), 0.001)
    }

    @Test
    fun maxStock_kilogramUnit_isHundredKilograms() {
        assertEquals(100.0, maxStockFor("кг"), 0.001)
    }

    @Test
    fun maxStock_millilitreAndLitre() {
        assertEquals(100_000.0, maxStockFor("мл"), 0.001)
        assertEquals(100.0, maxStockFor("л"), 0.001)
    }

    @Test
    fun maxStock_unknownUnit_fallsBackToOneThousand() {
        assertEquals(1000.0, maxStockFor("шт"), 0.001)
    }

    @Test
    fun maxStock_ignoresCaseAndSpaces() {
        assertEquals(100.0, maxStockFor(" КГ "), 0.001)
        assertEquals(100_000.0, maxStockFor(" Г "), 0.001)
    }

    @Test
    fun formatQuantity_smallGrams_staysInGrams() {
        assertEquals("500 г", formatQuantity(500.0, "г"))
        assertEquals("999 г", formatQuantity(999.0, "г"))
    }

    @Test
    fun formatQuantity_thousandGrams_becomesKilograms() {
        assertEquals("1 кг", formatQuantity(1000.0, "г"))
        assertEquals("1,5 кг", formatQuantity(1500.0, "г"))
        assertEquals("100 кг", formatQuantity(100_000.0, "г"))
    }

    @Test
    fun formatQuantity_millilitres_becomesLitres() {
        assertEquals("500 мл", formatQuantity(500.0, "мл"))
        assertEquals("1 л", formatQuantity(1000.0, "мл"))
        assertEquals("2,5 л", formatQuantity(2500.0, "мл"))
    }

    @Test
    fun formatQuantity_kilogramsAndPieces_keepUnit() {
        assertEquals("2,5 кг", formatQuantity(2.5, "кг"))
        assertEquals("2500 шт", formatQuantity(2500.0, "шт"))
    }

    @Test
    fun formatQuantity_zero_isFormatted() {
        assertEquals("0 г", formatQuantity(0.0, "г"))
        assertEquals("0 кг", formatQuantity(0.0, "кг"))
    }

    @Test
    fun formatQuantity_twoDecimalPlacesOnly() {
        assertEquals("1,23 кг", formatQuantity(1.234, "кг"))
    }
}