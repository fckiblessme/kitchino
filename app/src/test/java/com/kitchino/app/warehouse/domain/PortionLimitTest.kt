package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortionLimitTest {

    @Test
    fun normalCase_fewPortionsInStock_allows() {
        val decision = decidePortionLimit(batchSize = 5, portionsInStock = 0, portionsToday = 0)
        assertEquals(PortionLimitDecision.Allowed, decision)
    }

    @Test
    fun boundaryCase_exactlyMaxInStock_allows() {
        val decision = decidePortionLimit(batchSize = 5, portionsInStock = 15, portionsToday = 15)
        assertEquals(PortionLimitDecision.Allowed, decision)
    }

    @Test
    fun boundaryCase_onePortionOverMaxInStock_rejects() {
        val decision = decidePortionLimit(batchSize = 5, portionsInStock = 16, portionsToday = 0)
        assertTrue(decision is PortionLimitDecision.Exceeded)
        val exceeded = decision as PortionLimitDecision.Exceeded
        assertEquals(MAX_DISH_PORTIONS_IN_STOCK, exceeded.limitPortions)
        assertEquals(16, exceeded.currentPortions)
        assertEquals(false, exceeded.perDay)
    }

    @Test
    fun boundaryCase_exactlyMaxPerDay_allows() {
        val decision = decidePortionLimit(batchSize = 5, portionsInStock = 0, portionsToday = 55)
        assertEquals(PortionLimitDecision.Allowed, decision)
    }

    @Test
    fun boundaryCase_onePortionOverMaxPerDay_rejects() {
        val decision = decidePortionLimit(batchSize = 5, portionsInStock = 0, portionsToday = 56)
        assertTrue(decision is PortionLimitDecision.Exceeded)
        val exceeded = decision as PortionLimitDecision.Exceeded
        assertEquals(MAX_DISH_PORTIONS_PER_DAY, exceeded.limitPortions)
        assertEquals(56, exceeded.currentPortions)
        assertEquals(true, exceeded.perDay)
    }

    @Test
    fun bothLimitsExceeded_rejectsByStockFirst() {
        val decision = decidePortionLimit(batchSize = 10, portionsInStock = 25, portionsToday = 100)
        assertTrue(decision is PortionLimitDecision.Exceeded)
        assertEquals(false, (decision as PortionLimitDecision.Exceeded).perDay)
    }

    @Test
    fun emptyStockAndEmptyHistory_allowsAnySingleBatch() {
        val decision = decidePortionLimit(
            batchSize = MAX_DISH_PORTIONS_IN_STOCK,
            portionsInStock = 0,
            portionsToday = 0
        )
        assertEquals(PortionLimitDecision.Allowed, decision)
    }

    @Test
    fun customLimits_areRespected() {
        val decision = decidePortionLimit(
            batchSize = 3,
            portionsInStock = 0,
            portionsToday = 0,
            maxInStock = 2,
            maxPerDay = 100
        )
        assertTrue(decision is PortionLimitDecision.Exceeded)
        assertEquals(2, (decision as PortionLimitDecision.Exceeded).limitPortions)
    }
}