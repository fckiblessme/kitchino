package com.kitchino.app.dishbatch.ui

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
                    appliedDiscountPercent = if(batch.status == Status.WITH_SALE && previous?.decisionType == DecisionType.DISCOUNT) {
                        previous.discountPercent
                    } else {
                        null
                    }
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS), emptyList())

    fun applyDecision(item: BatchUI) = viewModelScope.launch {
        val empId = employeeApi.getCurrentEmployeeId()
        val action = when (item.discountDecision.decisionType) {
            DecisionType.WRITE_OFF -> "WRITE_OFF_PRODUCTS"
            DecisionType.DISCOUNT -> "APPLICATION_DISCOUNT"
            DecisionType.NO_ACTION -> {_messages.send("Для этой партии нет рекомендованного действия")
            return@launch}
        }
        if(!employeeApi.hasPermission(empId, action)) {
            _messages.send("Недостаточно прав для этого действия")
            return@launch
        }
        val author = employeeDao.findById(empId)?.name ?: "Сотрудник #$empId"
        decisionDao.insertNewDecision(
            DiscountDecisionEntity(
                0, item.dishBatchEntity.idDishBatch,
                item.discountDecision.decisionType,
                item.discountDecision.discountPercent,
                System.currentTimeMillis(), author,
                item.discountDecision.discountReason
            )
        )
        when (item.discountDecision.decisionType) {
            DecisionType.WRITE_OFF ->
                batchDao.updateExistingBatch(item.dishBatchEntity.copy(status = Status.WRITTEN_OFF))
            DecisionType.DISCOUNT ->
                batchDao.updateExistingBatch(item.dishBatchEntity.copy(status = Status.WITH_SALE))
            DecisionType.NO_ACTION -> {}
        }

        auditApi.logAction(
            actorId = empId,
            action = item.discountDecision.decisionType.name,
            payload = "batch=${item.dishBatchEntity.idDishBatch} reason=${item.discountDecision.discountReason}"
        )

        auditEventSender.send(
            listOf(
                AuditEvent(
                    batchId = item.dishBatchEntity.idDishBatch,
                    action = item.discountDecision.decisionType.name,
                    discountPercent = item.discountDecision.discountPercent,
                    reason = item.discountDecision.discountReason
                )
            )
        )
    }

    fun writeOffBatch(item: BatchUI) = viewModelScope.launch {
        val empId = employeeApi.getCurrentEmployeeId()
        if (!employeeApi.hasPermission(empId, "WRITE_OFF_PRODUCTS")){
            _messages.send("Недостаточно прав для списания")
            return@launch
        }
        val author = employeeDao.findById(empId)?.name ?: "Сотрудник #$empId"
        decisionDao.insertNewDecision(
            DiscountDecisionEntity(
                0, item.dishBatchEntity.idDishBatch,
                DecisionType.WRITE_OFF, null,
                System.currentTimeMillis(), author,
                "Списано вручную (свайп)"
            )
        )
        batchDao.updateExistingBatch(item.dishBatchEntity.copy(status = Status.WRITTEN_OFF))
        auditApi.logAction(
            actorId = empId,
            action = DecisionType.WRITE_OFF.name,
            payload = "batch=${item.dishBatchEntity.idDishBatch} reason=manual_swipe"
        )
        auditEventSender.send(
            listOf(
                AuditEvent(
                    batchId = item.dishBatchEntity.idDishBatch,
                    action = DecisionType.WRITE_OFF.name,
                    discountPercent = null,
                    reason = "Списано вручную (свайп)"
                )
            )
        )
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
                database.withTransaction {
                    require(soldQuantity > 0) {
                        "Укажите количество больше нуля"
                    }
                    val batch = batchDao.getBatchById(item.dishBatchEntity.idDishBatch)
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

                    val appliedDiscount = if (batch.status == Status.WITH_SALE) {
                        val decision = decisionDao.getLatestDecisionByBatch(batch.idDishBatch)
                        require(decision?.decisionType == DecisionType.DISCOUNT) {
                            "Не удалось определить скидку. Обновите экран"
                        }
                        requireNotNull(decision?.discountPercent) {
                            "У применённой скидки не указан процент"
                        }
                    } else {
                        null
                    }
                    require(
                        appliedDiscount == null ||
                            (appliedDiscount.isFinite() && appliedDiscount in 0.0..100.0)
                    ) {
                        "Некорректная скидка"
                    }
                    val unitPrice = calculateBatchUnitPrice(batch.basePriceKopecks, appliedDiscount)
                    require(batch.basePriceKopecks == null || unitPrice != null) {
                        "Некорректная цена или скидка"
                    }
                    val total = unitPrice?.let { Math.multiplyExact(it, soldQuantity.toLong()) }
                    val newQuantity = batch.quantity - soldQuantity
                    val newStatus = if (newQuantity == 0) {
                        Status.SOLD_OUT
                    } else {
                        batch.status
                    }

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
                    batchDao.updateExistingBatch(
                        batch.copy(quantity = newQuantity, status = newStatus)
                    )
                    val unitPriceText = unitPrice?.let {
                        java.math.BigDecimal.valueOf(it, 2)
                            .toPlainString().replace('.', ',') + " ₽"
                    } ?: "не задана"
                    val totalText = total?.let {
                        java.math.BigDecimal.valueOf(it, 2)
                            .toPlainString().replace('.', ',') + " ₽"
                    } ?: "неизвестна"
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
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ArithmeticException) {
                _messages.send("Слишком большая сумма продажи")
            } catch (e: IllegalArgumentException) {
                _messages.send(e.message ?: "Некорректные данные продажи")
            } catch (e: Exception) {
                _messages.send("Не удалось сохранить продажу")
            } finally {
                _isSelling.value =  false
                saleMutex.unlock()
            }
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
