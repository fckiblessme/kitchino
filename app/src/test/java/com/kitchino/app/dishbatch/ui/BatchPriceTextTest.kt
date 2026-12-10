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
    fun `whole rubles retain two decimal places`() {
        assertEquals("Цена: 250,00 ₽ за порцию", formatBatchPrice(25000L))
    }

    @Test
    fun `kopecks and large amounts do not lose precision`() {
        assertEquals("Цена: 0,01 ₽ за порцию", formatBatchPrice(1L))
        assertEquals("Цена: 92233720368547758,07 ₽ за порцию", formatBatchPrice(Long.MAX_VALUE))
    }
}
