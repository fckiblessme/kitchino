package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortionLimitErrorHuntTest {

    @Test
    fun maxInStock_constantIsConsistentWithBoundaryTest() {
        assertTrue(
            "MAX_DISH_PORTIONS_IN_STOCK должен быть >= 20, иначе boundary-тест противоречив",
            MAX_DISH_PORTIONS_IN_STOCK >= 20
        )
    }

    @Test
    fun exactlyAtLimit_allows_andOneOver_rejects() {
        val atLimit = decidePortionLimit(
            batchSize = MAX_DISH_PORTIONS_IN_STOCK,
            portionsInStock = 0,
            portionsToday = 0
        )
        assertEquals(PortionLimitDecision.Allowed, atLimit)

        val overLimit = decidePortionLimit(
            batchSize = MAX_DISH_PORTIONS_IN_STOCK + 1,
            portionsInStock = 0,
            portionsToday = 0
        )
        assertTrue(overLimit is PortionLimitDecision.Exceeded)
    }

    @Test
    fun negativeBatchSize_shouldNotBeAllowed() {
        val decision = decidePortionLimit(
            batchSize = -1,
            portionsInStock = 0,
            portionsToday = 0
        )
        assertTrue(
            "Отрицательный batchSize не должен проходить как Allowed",
            decision is PortionLimitDecision.Exceeded
        )
    }

    @Test
    fun zeroBatchSize_behaviorIsExplicit() {
        val decision = decidePortionLimit(
            batchSize = 0,
            portionsInStock = 0,
            portionsToday = 0
        )
        assertEquals(PortionLimitDecision.Allowed, decision)
    }

    @Test
    fun stockLimitAndPerDayLimit_areIndependent() {
        val byStock = decidePortionLimit(
            batchSize = 10,
            portionsInStock = MAX_DISH_PORTIONS_IN_STOCK,
            portionsToday = 0
        )
        val byDay = decidePortionLimit(
            batchSize = 10,
            portionsInStock = 0,
            portionsToday = MAX_DISH_PORTIONS_PER_DAY
        )
        assertTrue(byStock is PortionLimitDecision.Exceeded)
        assertTrue(byDay is PortionLimitDecision.Exceeded)
        assertEquals(false, (byStock as PortionLimitDecision.Exceeded).perDay)
        assertEquals(true, (byDay as PortionLimitDecision.Exceeded).perDay)
    }
}