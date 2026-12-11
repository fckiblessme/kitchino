package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test


class WarehouseLimitsTest {

    @Test
    fun defaults_areValid() {
        assertTrue(WarehouseLimits.DEFAULT.isValid())
        assertEquals(20, WarehouseLimits.DEFAULT.maxPortionsInStock)
        assertEquals(60, WarehouseLimits.DEFAULT.maxPortionsPerDay)
    }

    @Test
    fun zeroOrNegativeLimits_areInvalid() {
        assertFalse(WarehouseLimits(maxPortionsInStock = 0).isValid())
        assertFalse(WarehouseLimits(maxPortionsPerDay = 0).isValid())
        assertFalse(WarehouseLimits(maxStockKilograms = 0.0).isValid())
        assertFalse(WarehouseLimits(maxStockKilograms = Double.NaN).isValid())
    }

    @Test
    fun stockLimitAboveDailyLimit_isInvalid() {
        assertFalse(
            WarehouseLimits(maxPortionsInStock = 50, maxPortionsPerDay = 10).isValid()
        )
        assertTrue(
            WarehouseLimits(maxPortionsInStock = 10, maxPortionsPerDay = 10).isValid()
        )
    }

    @Test
    fun maxStockFor_usesConfiguredKilograms() {
        assertEquals(50_000.0, maxStockFor("г", 50.0), 0.001)
        assertEquals(50.0, maxStockFor("кг", 50.0), 0.001)
        assertEquals(200_000.0, maxStockFor("мл", 200.0), 0.001)
    }

    @Test
    fun maxStockFor_withoutConfig_usesHundredKilograms() {
        assertEquals(100_000.0, maxStockFor("г"), 0.001)
    }
}