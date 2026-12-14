package com.kitchino.app.dishbatch.data

import androidx.room.withTransaction
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.dishbatch.domain.DiscountPercent

/** Сохраняет решение, актуальную партию и основной журнал одной транзакцией Room. */
class BatchDecisionStore(
    private val database: AppDatabase,
    private val auditApi: AuditApi
) {
    suspend fun save(
        decision: DiscountDecisionEntity,
        actorId: Long,
        auditPayload: String
    ) {
        database.withTransaction {
            val batchDao = database.returnDishBatchDao()
            val batch = batchDao.getBatchById(decision.idBatch)
                ?: throw IllegalArgumentException("Партия не найдена")
            require(batch.status == Status.ACTIVE || batch.status == Status.WITH_SALE) {
                "Эта партия уже продана или списана"
            }
            val newStatus = when (decision.decisionType) {
                DecisionType.WRITE_OFF -> Status.WRITTEN_OFF
                DecisionType.DISCOUNT -> {
                    require(batch.expiresAt > System.currentTimeMillis()) {
                        "Нельзя применить скидку к просроченному блюду. Спишите его"
                    }
                    val percent = decision.discountPercent
                    require(percent != null && percent.isFinite() && percent in 0.0..DiscountPercent.MAX) {
                        "Некорректная скидка"
                    }
                    Status.WITH_SALE
                }
                DecisionType.NO_ACTION -> throw IllegalArgumentException(
                    "Для этой партии нет рекомендованного действия"
                )
            }
            database.returnDiscountDecisionDao().insertNewDecision(decision)
            // Не используем копию с экрана: после продажи количество могло измениться.
            batchDao.updateExistingBatch(batch.copy(status = newStatus))
            auditApi.logAction(actorId, decision.decisionType.name, auditPayload)
        }
    }
}
