package com.kitchino.app.dishbatch.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.kitchino.app.audit.AuditEvent
import com.kitchino.app.audit.AuditEventSender
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.ConsumeResult
import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.dishbatch.data.DecisionType
import com.kitchino.app.dishbatch.data.DiscountDecisionDao
import com.kitchino.app.dishbatch.data.DiscountDecisionEntity
import com.kitchino.app.dishbatch.data.DishBatchDao
import com.kitchino.app.dishbatch.data.DishBatchEntity
import com.kitchino.app.dishbatch.data.SalesLogDao
import com.kitchino.app.dishbatch.data.SalesLogEntity
import com.kitchino.app.dishbatch.data.Status
import com.kitchino.app.dishbatch.domain.DiscountDecision
import com.kitchino.app.dishbatch.domain.DiscountDecisionProvider
import com.kitchino.app.dishbatch.domain.HysteresisDiscountDecision
import com.kitchino.app.dishbatch.domain.SalesVelocity
import com.kitchino.app.dishbatch.domain.VelocityDiscountDecision
import com.kitchino.app.employee.data.EmployeeDao
import com.kitchino.app.warehouse.data.dao.RecipeDao
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5_000L

data class BatchUI (
    val dishBatchEntity: DishBatchEntity,
    val discountDecision: DiscountDecision,
    val dishName: String,
    val employeeName: String,
    val appliedDiscountPercent: Double? = null
)

private fun DiscountDecisionEntity.toDomainDecision() = DiscountDecision(
    decisionType = decisionType,
    discountPercent = discountPercent,
    discountReason = reason.orEmpty()
)

class DishBatchViewModel(
    private val batchDao: DishBatchDao,
    private val decisionDao: DiscountDecisionDao,
    private val salesLogDao: SalesLogDao,
    private val decisionProvider: DiscountDecisionProvider,
    private val auditApi: AuditApi,
    private val employeeApi: EmployeeApi,
    private val recipeDao: RecipeDao,
    private val employeeDao: EmployeeDao,
    private val auditEventSender: AuditEventSender,
    private val database: AppDatabase
) : ViewModel() {
    private val _messages = Channel<String>(Channel.BUFFERED)
    private val saleMutex = Mutex()
    private val _isSelling = MutableStateFlow(false)
    val isSelling: StateFlow<Boolean> = _isSelling.asStateFlow()
    val messages = _messages.receiveAsFlow()
    val activeBatchesWithDecisions: StateFlow<List<BatchUI>> = batchDao.getLiveBatches()
        .map { batches ->
            val now = System.currentTimeMillis()
            val windowStart = now - SalesVelocity.OBSERVATION_WINDOW_MILLIS.toLong()
            batches.map { batch ->
                val dish = recipeDao.getRecipeById(batch.idDish)
                val employee = employeeDao.findById(batch.idEmployee)
                val sold = salesLogDao.getSoldQuantitySince(batch.idDish, windowStart)
                val earliestSale = salesLogDao.getEarliestSale(batch.idDish, windowStart)
                val velocity = SalesVelocity.calculatePortionsPerHour(
                    sold, earliestSale, now, SalesVelocity.OBSERVATION_WINDOW_MILLIS
                )
                val previous = decisionDao.getLatestDecisionByBatch(batch.idDishBatch)?.toDomainDecision()
                val decision = HysteresisDiscountDecision(
                    previous,
                    VelocityDiscountDecision(velocity, base = decisionProvider)
                ).recommendAction(batch, now)
                BatchUI(
                    dishBatchEntity = batch,
                    discountDecision = decision,
                    dishName = dish?.dishName ?: "Блюдо #${batch.idDish}",
                    employeeName = employee?.name ?: "Сотрудник #${batch.idEmployee}",
                    appliedDiscountPercent = if (
                        batch.status == Status.WITH_SALE && previous?.decisionType == DecisionType.DISCOUNT
                    ) {
                        previous.discountPercent
                    } else {
                        null
                    }
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS), emptyList())

    private val decisionStore = com.kitchino.app.dishbatch.data.BatchDecisionStore(database, auditApi)
    private val decisionMutex = Mutex()

    fun applyDecision(item: BatchUI) = viewModelScope.launch {
        val decision = item.discountDecision
        val permission = when (decision.decisionType) {
            DecisionType.WRITE_OFF -> "WRITE_OFF_PRODUCTS"
            DecisionType.DISCOUNT -> "APPLICATION_DISCOUNT"
            DecisionType.NO_ACTION -> {
                _messages.send("Для этой партии нет рекомендованного действия")
                return@launch
            }
        }
        saveDecision(item, decision, permission, "Недостаточно прав для этого действия",
            "batch=${item.dishBatchEntity.idDishBatch} reason=${decision.discountReason}")
    }

    fun writeOffBatch(item: BatchUI) = viewModelScope.launch {
        saveDecision(
            item,
            DiscountDecision(DecisionType.WRITE_OFF, null, "Списано вручную (свайп)"),
            "WRITE_OFF_PRODUCTS",
            "Недостаточно прав для списания",
            "batch=${item.dishBatchEntity.idDishBatch} reason=manual_swipe"
        )
    }

    private suspend fun saveDecision(
        item: BatchUI,
        decision: DiscountDecision,
        permission: String,
        deniedMessage: String,
        auditPayload: String
    ) {
        if (!decisionMutex.tryLock()) {
            _messages.send("Действие уже выполняется")
            return
        }
        try {
            val empId = employeeApi.getCurrentEmployeeId()
            if (!employeeApi.hasPermission(empId, permission)) {
                _messages.send(deniedMessage)
                return
            }
            val author = employeeDao.findById(empId)?.name ?: "Сотрудник #$empId"
            decisionStore.save(
                DiscountDecisionEntity(
                    idBatch = item.dishBatchEntity.idDishBatch,
                    decisionType = decision.decisionType,
                    discountPercent = decision.discountPercent,
                    decidedAt = System.currentTimeMillis(),
                    decidedBy = author,
                    reason = decision.discountReason
                ),
                actorId = empId,
                auditPayload = auditPayload
            )
            // IPC не участвует в транзакции: основной журнал уже сохранён в Room.
            val delivered = deliverAuditEvent(item, decision)
            if (!delivered) {
                _messages.send("Действие сохранено. Дополнительной службе журнала событие не доставлено")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            _messages.send(e.message ?: "Некорректные данные действия")
        } catch (e: android.database.SQLException) {
            Log.e("DishBatch", "Ошибка сохранения решения", e)
            _messages.send("Не удалось сохранить действие. Изменения отменены")
        } finally {
            decisionMutex.unlock()
        }
    }

    private suspend fun deliverAuditEvent(item: BatchUI, decision: DiscountDecision): Boolean = try {
        auditEventSender.send(listOf(AuditEvent(
            batchId = item.dishBatchEntity.idDishBatch,
            action = decision.decisionType.name,
            discountPercent = decision.discountPercent,
            reason = decision.discountReason
        )))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        Log.w("DishBatch", "Служба журнала недоступна", e)
        false
    } catch (e: SecurityException) {
        Log.w("DishBatch", "Нет доступа к службе журнала", e)
        false
    }

    private fun auditPrice(kopecks: Long?, fallback: String): String =
        kopecks?.let {
            java.math.BigDecimal.valueOf(it, 2).toPlainString().replace('.', ',') + " ₽"
        } ?: fallback

    private suspend fun saleBatch(batchId: Long, soldQuantity: Int): DishBatchEntity {
        require(soldQuantity > 0) { "Укажите количество больше нуля" }
        val batch = batchDao.getBatchById(batchId)
            ?: throw IllegalArgumentException("Партия не найдена")
        require(batch.status == Status.ACTIVE || batch.status == Status.WITH_SALE) {
            "Эта партия уже продана или списана. "
        }
        require(batch.expiresAt > System.currentTimeMillis()) {
            "Нельзя травить гостей просрочкой. Спишите блюдо"
        }
        require(soldQuantity <= batch.quantity) {
            "Недостаточно порций. Осталось: ${batch.quantity}"
        }
        return batch
    }

    private suspend fun appliedDiscountFor(batch: DishBatchEntity): Double? {
        if (batch.status != Status.WITH_SALE) return null
        val decision = decisionDao.getLatestDecisionByBatch(batch.idDishBatch)
        require(decision?.decisionType == DecisionType.DISCOUNT) {
            "Не удалось определить скидку. Обновите экран"
        }
        val percent = requireNotNull(decision?.discountPercent) {
            "У применённой скидки не указан процент"
        }
        require(percent.isFinite() && percent in 0.0..com.kitchino.app.dishbatch.domain.DiscountPercent.MAX) {
            "Некорректная скидка"
        }
        return percent
    }

    fun recordSale(item: BatchUI, soldQuantity: Int, onSuccess: () -> Unit) {
        viewModelScope.launch {
            if (!saleMutex.tryLock()) {
                _messages.send("Продажа уже выполняется")
                return@launch
            }
            _isSelling.value = true
            try {
                val empId = employeeApi.getCurrentEmployeeId()
                saveSale(item, soldQuantity, empId)
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ArithmeticException) {
                Log.w("DishBatch", "Переполнение суммы продажи", e)
                _messages.send("Слишком большая сумма продажи")
            } catch (e: IllegalArgumentException) {
                _messages.send(e.message ?: "Некорректные данные продажи")
            } catch (e: android.database.SQLException) {
                Log.e("DishBatch", "Ошибка сохранения продажи", e)
                _messages.send("Не удалось сохранить продажу")
            } finally {
                _isSelling.value = false
                saleMutex.unlock()
            }
        }
    }

    private suspend fun saveSale(item: BatchUI, soldQuantity: Int, empId: Long) {
        database.withTransaction {
            val batch = saleBatch(item.dishBatchEntity.idDishBatch, soldQuantity)
            val appliedDiscount = appliedDiscountFor(batch)
            val unitPrice = calculateBatchUnitPrice(batch.basePriceKopecks, appliedDiscount)
            require(batch.basePriceKopecks == null || unitPrice != null) {
                "Некорректная цена или скидка"
            }
            val total = unitPrice?.let { Math.multiplyExact(it, soldQuantity.toLong()) }
            val newQuantity = batch.quantity - soldQuantity
            val newStatus = if (newQuantity == 0) Status.SOLD_OUT else batch.status
            salesLogDao.insertNewSale(
                SalesLogEntity(
                    idDish = batch.idDish,
                    quantity = soldQuantity,
                    timestamp = System.currentTimeMillis(),
                    unitPriceKopecks = unitPrice,
                    appliedDiscountPercent = appliedDiscount,
                    totalKopecks = total
                )
            )
            batchDao.updateExistingBatch(batch.copy(quantity = newQuantity, status = newStatus))
            val unitPriceText = auditPrice(unitPrice, "не задана")
            val totalText = auditPrice(total, "неизвестна")
            auditApi.logAction(
                actorId = empId,
                action = "SALE",
                payload = "Продажа: ${item.dishName}; " +
                    "партия №${batch.idDishBatch}; " +
                    "количество: $soldQuantity; " +
                    "цена за порцию: $unitPriceText; " +
                    "скидка: ${appliedDiscount ?: 0.0}%; " +
                    "сумма: $totalText"
            )
        }
    }
}

class DishBatchViewModelFactory(
    private val batchDao: DishBatchDao,
    private val decisionDao: DiscountDecisionDao,
    private val salesLogDao: SalesLogDao,
    private val decisionProvider: DiscountDecisionProvider,
    private val auditApi: AuditApi,
    private val employeeApi: EmployeeApi,
    private val recipeDao: RecipeDao,
    private val employeeDao: EmployeeDao,
    private val auditEventSender: AuditEventSender,
    private val database: AppDatabase
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return DishBatchViewModel(
            batchDao, decisionDao, salesLogDao, decisionProvider, auditApi, employeeApi,
            recipeDao, employeeDao, auditEventSender, database
        ) as T
    }
}
