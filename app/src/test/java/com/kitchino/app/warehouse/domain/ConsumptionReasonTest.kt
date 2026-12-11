package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ConsumptionReasonTest {

    @Test
    fun recipeReason_hasLabel() {
        assertEquals("Приготовление блюда", reasonLabel(REASON_CONSUME_RECIPE))
    }

    @Test
    fun expiredReason_hasLabel() {
        assertEquals("Истёк срок годности", reasonLabel(REASON_EXPIRED))
    }

    @Test
    fun supplyReason_hasLabel() {
        assertEquals("Поставка", reasonLabel(REASON_SUPPLY))
    }

    @Test
    fun unknownReason_isShownAsIs() {
        assertEquals("manual", reasonLabel("manual"))
    }
}