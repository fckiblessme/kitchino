package com.kitchino.app.warehouse.domain

const val MAX_DISH_PORTIONS_IN_STOCK = 20

const val MAX_DISH_PORTIONS_PER_DAY = 60

sealed interface PortionLimitDecision {

    data object Allowed : PortionLimitDecision

    data class Exceeded(
        val limitPortions: Int,
        val currentPortions: Int,
        val perDay: Boolean
    ) : PortionLimitDecision
}


fun decidePortionLimit(
    batchSize: Int,
    portionsInStock: Int,
    portionsToday: Int,
    maxInStock: Int = MAX_DISH_PORTIONS_IN_STOCK,
    maxPerDay: Int = MAX_DISH_PORTIONS_PER_DAY
): PortionLimitDecision {
    if (batchSize < 0) {
        return PortionLimitDecision.Exceeded(
            limitPortions = 0,
            currentPortions = portionsInStock,
            perDay = false
        )
    }
    if (portionsInStock + batchSize > maxInStock) {
        return PortionLimitDecision.Exceeded(
            limitPortions = maxInStock,
            currentPortions = portionsInStock,
            perDay = false
        )
    }
    if (portionsToday + batchSize > maxPerDay) {
        return PortionLimitDecision.Exceeded(
            limitPortions = maxPerDay,
            currentPortions = portionsToday,
            perDay = true
        )
    }
    return PortionLimitDecision.Allowed
}