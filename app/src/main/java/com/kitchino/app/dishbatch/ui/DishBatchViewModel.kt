package com.kitchino.app.dishbatch.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.audit.AuditEvent
import com.kitchino.app.audit.AuditEventSender
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.EmployeeApi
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    private val auditEventSender: AuditEventSender
) : ViewModel() {
    private val _messages = Channel<String>(Channel.BUFFERED)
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

    fun recordSale(item: BatchUI, soldQuantity: Int) {
        if (soldQuantity <= 0) return
        val sold = minOf(soldQuantity, item.dishBatchEntity.quantity)
        viewModelScope.launch {
            if(item.dishBatchEntity.expiresAt <= System.currentTimeMillis()) {
                _messages.send("Нельзя травить гостей просрочкой. Спишите блюдо")
                return@launch
            }
            val unitPrice = calculateBatchUnitPrice(
                item.dishBatchEntity.basePriceKopecks,
                item.appliedDiscountPercent
            )

            val total = try {
                unitPrice?.let { Math.multiplyExact(it, sold.toLong())}
            } catch (e: ArithmeticException) {
                _messages.send("Слишком большая сумма продажи")
                return@launch
            }
            salesLogDao.insertNewSale(
                SalesLogEntity(
                    idDish = item.dishBatchEntity.idDish,
                    quantity = sold,
                    timestamp = System.currentTimeMillis(),
                    unitPriceKopecks = unitPrice,
                    appliedDiscountPercent = item.appliedDiscountPercent,
                    totalKopecks = total
                )
            )
            val newQuantity = item.dishBatchEntity.quantity - sold
            val newStatus = if (newQuantity == 0) Status.SOLD_OUT else item.dishBatchEntity.status
            batchDao.updateExistingBatch(
                item.dishBatchEntity.copy(quantity = newQuantity, status = newStatus)
            )
            val empId = employeeApi.getCurrentEmployeeId()
            val unitPriceText = unitPrice?.let {
                java.math.BigDecimal.valueOf(it, 2).toPlainString().replace('.', ',') +
                        "Р"
            } ?: "не задана"
            val totalText = total?.let { java.math.BigDecimal.valueOf(it, 2).toPlainString().replace('.', ',')+ "Р"} ?: "неизвестна"
            auditApi.logAction(actorId = empId, action = "SALE", payload = "Продажа: ${item.dishName};" +
            "партия №${item.dishBatchEntity.idDishBatch};" + "количество: $sold;" + "цена за порцию: ${unitPriceText};" + "скидка: ${item.appliedDiscountPercent ?: 0.0}%;" +
            "сумма: $totalText")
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
    private val auditEventSender: AuditEventSender
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return DishBatchViewModel(
            batchDao, decisionDao, salesLogDao, decisionProvider, auditApi, employeeApi,
            recipeDao, employeeDao, auditEventSender
        ) as T
    }
}
