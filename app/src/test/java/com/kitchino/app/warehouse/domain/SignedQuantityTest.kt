package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SignedQuantityTest {

    @Test
    fun consumption_hasMinusSign() {
        assertEquals("-150 г", formatSignedQuantity(-150.0, "г"))
        assertEquals("-500 мл", formatSignedQuantity(-500.0, "мл"))
        assertEquals("-2 кг", formatSignedQuantity(-2000.0, "г"))
    }

    @Test
    fun supply_hasPlusSign() {
        assertEquals("+2 кг", formatSignedQuantity(2000.0, "г"))
        assertEquals("+150 г", formatSignedQuantity(150.0, "г"))
        assertEquals("+2,5 л", formatSignedQuantity(2500.0, "мл"))
    }

    @Test
    fun zero_isShownWithPlus() {
        assertEquals("+0 г", formatSignedQuantity(0.0, "г"))
    }

    @Test
    fun signDoesNotDuplicateUnitConversion() {
        assertEquals("+100 кг", formatSignedQuantity(100_000.0, "г"))
        assertEquals("-100 кг", formatSignedQuantity(-100_000.0, "г"))
    }
}