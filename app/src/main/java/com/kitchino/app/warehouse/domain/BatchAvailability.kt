package com.kitchino.app.warehouse.domain

import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity


fun isBatchUsable(batch: IngredientBatchEntity, nowMillis: Long): Boolean {
    return batch.remainingVolume > 0.0 && batch.expirationDate > nowMillis
}


fun usableBatches(
    batches: List<IngredientBatchEntity>,
    nowMillis: Long
): List<IngredientBatchEntity> {
    return batches
        .filter { isBatchUsable(it, nowMillis) }
        .sortedBy { it.expirationDate }
}


fun usableStock(batches: List<IngredientBatchEntity>, nowMillis: Long): Double {
    return batches
        .filter { isBatchUsable(it, nowMillis) }
        .sumOf { it.remainingVolume }
}


fun earliestUsableExpiration(
    batches: List<IngredientBatchEntity>,
    nowMillis: Long
): Long? {
    return batches
        .filter { isBatchUsable(it, nowMillis) }
        .minOfOrNull { it.expirationDate }
}


fun expiredWithStock(
    batches: List<IngredientBatchEntity>,
    nowMillis: Long
): List<IngredientBatchEntity> {
    return batches
        .filter { it.remainingVolume > 0.0 && it.expirationDate <= nowMillis }
        .sortedBy { it.expirationDate }
}