package com.kitchino.app.warehouse.domain

import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchAvailabilityTest {

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val DAY = 86_400_000L
    }

    private fun batch(
        id: Long,
        remaining: Double,
        expiresInDays: Long
    ) = IngredientBatchEntity(
        idBatch = id,
        idIngredient = 1L,
        initialVolume = remaining,
        remainingVolume = remaining,
        receivedAt = NOW - 5 * DAY,
        expirationDate = NOW + expiresInDays * DAY,
        supplyPricePerUnit = 0.1
    )

    @Test
    fun batchWithFutureExpiry_isUsable() {
        assertTrue(isBatchUsable(batch(1L, 100.0, 3), NOW))
    }

    @Test
    fun expiredBatch_isNotUsable() {
        assertFalse(isBatchUsable(batch(1L, 100.0, -1), NOW))
    }

    @Test
    fun batchExpiringExactlyNow_isNotUsable() {
        val edge = IngredientBatchEntity(
            idBatch = 1L,
            idIngredient = 1L,
            initialVolume = 100.0,
            remainingVolume = 100.0,
            receivedAt = NOW - DAY,
            expirationDate = NOW,
            supplyPricePerUnit = 0.1
        )
        assertFalse(isBatchUsable(edge, NOW))
    }

    @Test
    fun emptyBatch_isNotUsable() {
        assertFalse(isBatchUsable(batch(1L, 0.0, 5), NOW))
    }

    @Test
    fun usableBatches_filtersExpiredAndSortsByFefo() {
        val batches = listOf(
            batch(1L, 100.0, 10),
            batch(2L, 100.0, -2),
            batch(3L, 100.0, 2),
            batch(4L, 0.0, 1)
        )

        val usable = usableBatches(batches, NOW)

        assertEquals(listOf(3L, 1L), usable.map { it.idBatch })
    }

    @Test
    fun usableStock_ignoresExpiredAndEmpty() {
        val batches = listOf(
            batch(1L, 100.0, 10),
            batch(2L, 500.0, -1),
            batch(3L, 0.0, 5)
        )

        assertEquals(100.0, usableStock(batches, NOW), 0.001)
    }

    @Test
    fun usableStock_nothingUsable_isZero() {
        assertEquals(0.0, usableStock(listOf(batch(1L, 50.0, -3)), NOW), 0.001)
        assertEquals(0.0, usableStock(emptyList(), NOW), 0.001)
    }

    @Test
    fun earliestExpiration_ignoresExpiredBatches() {
        val batches = listOf(
            batch(1L, 100.0, -5),
            batch(2L, 100.0, 7),
            batch(3L, 100.0, 3)
        )

        assertEquals(NOW + 3 * DAY, earliestUsableExpiration(batches, NOW))
    }

    @Test
    fun earliestExpiration_onlyExpired_returnsNull() {
        assertNull(earliestUsableExpiration(listOf(batch(1L, 100.0, -1)), NOW))
    }

    @Test
    fun expiredWithStock_selectsOnlyExpiredWithRemainder() {
        val batches = listOf(
            batch(1L, 500.0, -1),
            batch(2L, 100.0, 10),
            batch(3L, 0.0, -3),
            batch(4L, 200.0, -5)
        )

        val expired = expiredWithStock(batches, NOW)

        assertEquals(listOf(4L, 1L), expired.map { it.idBatch })
    }

    @Test
    fun expiredWithStock_nothingExpired_isEmpty() {
        assertTrue(expiredWithStock(listOf(batch(1L, 100.0, 1)), NOW).isEmpty())
        assertTrue(expiredWithStock(emptyList(), NOW).isEmpty())
    }

    @Test
    fun expiredWithStock_keepsAmountForJournal() {
        val expired = expiredWithStock(listOf(batch(1L, 500.0, -1)), NOW)
        assertEquals(500.0, expired.single().remainingVolume, 0.001)
    }
}