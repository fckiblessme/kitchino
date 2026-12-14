package com.kitchino.app.dishbatch.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BatchPriceTextTest {
    @Test
    fun `missing price is not presented as free`() {
        assertEquals("Цена не задана", formatBatchPrice(null))
    }

    @Test
    fun `price is shown in rubles per portion`() {
        assertEquals("Цена: 250,50 ₽ за порцию", formatBatchPrice(25050L))
    }

    @Test
    fun `discounted price uses ruble sign for both amounts`() {
        assertEquals(
            "Со скидкой: 200,40 ₽ за порцию\nБез скидки: 250,50 ₽",
            formatBatchPrice(25050L, 20.0)
        )
    }

    @Test
    fun `whole rubles retain two decimal places`() {
        assertEquals("Цена: 250,00 ₽ за порцию", formatBatchPrice(25000L))
    }

    @Test
    fun `kopecks and large amounts do not lose precision`() {
        assertEquals("Цена: 0,01 ₽ за порцию", formatBatchPrice(1L))
        assertEquals("Цена: 92233720368547758,07 ₽ за порцию", formatBatchPrice(Long.MAX_VALUE))
    }
}
