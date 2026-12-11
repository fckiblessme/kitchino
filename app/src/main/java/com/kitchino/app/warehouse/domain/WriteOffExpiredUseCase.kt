package com.kitchino.app.warehouse.domain

import android.util.Log
import androidx.room.withTransaction
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.warehouse.data.entity.ConsumptionLogEntity

data class ExpiredWriteOff(
    val idBatch: Long,
    val idIngredient: Long,
    val amount: Double,
    val expirationDate: Long
)


class WriteOffExpiredUseCase(
    private val database: AppDatabase
) {

    suspend fun execute(): List<ExpiredWriteOff> {
        val now = System.currentTimeMillis()
        val withStock = database.returnIngredientBatchDao().getBatchesWithStock()
        val expired = expiredWithStock(withStock, now)
        if (expired.isEmpty()) {
            return emptyList()
        }

        val writeOffs = expired.map { batch ->
            ExpiredWriteOff(
                idBatch = batch.idBatch,
                idIngredient = batch.idIngredient,
                amount = batch.remainingVolume,
                expirationDate = batch.expirationDate
            )
        }

        database.withTransaction {
            val batchDao = database.returnIngredientBatchDao()
            val logDao = database.returnConsumptionLogDao()
            for (writeOff in writeOffs) {
                batchDao.zeroBatchVolume(writeOff.idBatch)
                logDao.insertNewLog(
                    ConsumptionLogEntity(
                        idIngredient = writeOff.idIngredient,
                        timestamp = now,
                        amount = writeOff.amount,
                        reason = REASON_EXPIRED,
                        idRecipe = null,
                        batchSize = null,
                        idEmployee = null
                    )
                )
            }
        }

        Log.d("WarehouseDiag", "Списано по сроку партий: ${writeOffs.size}")
        return writeOffs
    }
}