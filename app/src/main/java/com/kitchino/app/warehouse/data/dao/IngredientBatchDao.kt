package com.kitchino.app.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity


@Dao
interface IngredientBatchDao {

    // Добавление партии
    @Insert
    suspend fun insertNewBatch(batch: IngredientBatchEntity): Long

    // Добавление нескольких партий
    @Insert
    suspend fun insertAllBatches(batches: List<IngredientBatchEntity>)

    @Query("""
        select * from ingredient_batch
        where idIngredient = :ingredientId
        order by expirationDate asc
    """)
    suspend fun getAllBatches(ingredientId: Long): List<IngredientBatchEntity>

    @Query("""
        select * from ingredient_batch
        where remainingVolume > 0
        order by expirationDate asc
    """)
    suspend fun getBatchesWithStock(): List<IngredientBatchEntity>

    // Уменьшение остатка конкретной партии
    @Query("""
        update ingredient_batch set remainingVolume = remainingVolume - :amount
        where idBatch = :batchId
    """)
    suspend fun decreaseBatchVolume(batchId: Long, amount: Double)

    @Query("""
        update ingredient_batch set remainingVolume = 0.0
        where idBatch = :batchId
    """)
    suspend fun zeroBatchVolume(batchId: Long)

    // Удаление всех партий с истёкшим сроком
    @Query("""
        delete from ingredient_batch
        where expirationDate < :nowMillis and remainingVolume <= 0.0
    """)
    suspend fun deleteExpiredEmptyBatches(nowMillis: Long)

    @Query("delete from ingredient_batch where idIngredient = :ingredientId")
    suspend fun deleteBatchesForIngredient(ingredientId: Long)

}