package com.kitchino.app.dishbatch.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DishBatchDao {
    @Query("SELECT * FROM dish_batch WHERE status IN ('ACTIVE', 'WITH_SALE') ORDER BY expiresAt ASC")
    fun getLiveBatches(): Flow<List<DishBatchEntity>>

    @Query("SELECT COUNT(*) FROM dish_batch")
    suspend fun countBatches(): Int

    @Query(
        "SELECT COALESCE(SUM(quantity), 0) FROM dish_batch " +
                "WHERE idDish = :dishId AND status IN ('ACTIVE', 'WITH_SALE') " +
                "AND expiresAt > :nowMillis"
    )
    suspend fun getPortionsInStock(dishId: Long, nowMillis: Long): Int

    @Query(
        "SELECT COALESCE(SUM(quantity), 0) FROM dish_batch " +
                "WHERE idDish = :dishId AND madeAt >= :sinceMillis"
    )
    suspend fun getPortionsMadeSince(dishId: Long, sinceMillis: Long): Int

    @Insert
    suspend fun insertNewBatch(batch: DishBatchEntity): Long

    @Update
    suspend fun updateExistingBatch(batch: DishBatchEntity)

    @Query("SELECT * FROM dish_batch WHERE idDishBatch = :batchId LIMIT 1")
    suspend fun getBatchById(batchId: Long): DishBatchEntity?
}
