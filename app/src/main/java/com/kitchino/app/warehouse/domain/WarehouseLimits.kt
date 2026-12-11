package com.kitchino.app.warehouse.domain


data class WarehouseLimits(
    val maxPortionsInStock: Int = MAX_DISH_PORTIONS_IN_STOCK,
    val maxPortionsPerDay: Int = MAX_DISH_PORTIONS_PER_DAY,
    val maxStockKilograms: Double = MAX_STOCK_KILOGRAMS
) {

    fun isValid(): Boolean {
        if (maxPortionsInStock <= 0 || maxPortionsPerDay <= 0) return false
        if (maxPortionsInStock > maxPortionsPerDay) return false
        if (!maxStockKilograms.isFinite() || maxStockKilograms <= 0.0) return false
        return true
    }

    companion object {
        val DEFAULT = WarehouseLimits()
    }
}


data class WarehouseConfig(
    val limits: WarehouseLimits,
    val loaded: Boolean,
    val warning: String?
)