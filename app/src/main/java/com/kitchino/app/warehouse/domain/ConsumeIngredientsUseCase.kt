package com.kitchino.app.warehouse.domain

import android.database.SQLException
import android.util.Log
import androidx.room.withTransaction
import com.kitchino.app.BuildConfig
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.ConsumeResult
import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.core.contracts.MissingIngredient
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.dishbatch.data.DishBatchEntity
import com.kitchino.app.dishbatch.data.Status
import com.kitchino.app.warehouse.data.entity.ConsumptionLogEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import kotlin.collections.isNotEmpty
import java.util.Calendar
import java.util.concurrent.TimeUnit

class ConsumeIngredientsUseCase(
    private val database: AppDatabase,
    private val employeeApi: EmployeeApi,
    private val reportWriter: ConsumptionReportWriter? = null,
    private val auditApi: AuditApi? = null,
    private val writeOffExpired: WriteOffExpiredUseCase? = null,
    private val limits: WarehouseLimits = WarehouseLimits.DEFAULT
) {

    private val dishShelfLifeMs: Long = TimeUnit.HOURS.toMillis(2L)

    suspend fun execute(recipeId: Long, batchSize: Int): ConsumeResult {
        // Проверка количества порций
        require(batchSize > 0) { "batchSize должен быть положительным" }
        writeOffExpired?.execute()
        Log.d(
            "WarehouseDiag",
            "Запуск списания: версия ${BuildConfig.VERSION_NAME}, SHA ${BuildConfig.GIT_SHA}, рецепт=$recipeId, порций=$batchSize"
        )

        val employeeId = employeeApi.getCurrentEmployeeId()

        if (!employeeApi.hasPermission(employeeId, "MAKE_DISH")) {
            Log.w("WarehouseDiag", "Отказ: у сотрудника $employeeId нет права MAKE_DISH")
            return ConsumeResult.NotPermitted
        }

        // Проверка существования рецепта
        val recipe = database.returnRecipeDao().getRecipeById(recipeId)
        if (recipe == null) {
            return ConsumeResult.RecipeNotFound
        }

        val now = System.currentTimeMillis()

        val portionsInStock = database.returnDishBatchDao()
            .getPortionsInStock(recipeId, now)

        val portionsToday = database.returnDishBatchDao()
            .getPortionsMadeSince(recipeId, startOfDayMillis())

        val limitDecision = decidePortionLimit(
            batchSize = batchSize,
            portionsInStock = portionsInStock,
            portionsToday = portionsToday,
            maxInStock = limits.maxPortionsInStock,
            maxPerDay = limits.maxPortionsPerDay
        )
        if (limitDecision is PortionLimitDecision.Exceeded) {
            return ConsumeResult.DishLimitReached(
                limitPortions = limitDecision.limitPortions,
                currentPortions = limitDecision.currentPortions,
                perDay = limitDecision.perDay
            )
        }

        // Состав рецепта
        val composition = database.returnRecipeDao().getRecipeComposition(recipeId)
        if (composition.isEmpty()) {
            // Рецепт без состава
            return ConsumeResult.Success()
        }

        // Проверка хватает ли ингредиентов
        val missingList = findMissingIngredients(composition, batchSize)
        if (missingList.isNotEmpty()) {
            return ConsumeResult.InsufficientStock(missingList)
        }

        // Списание ингредиентов
        var dishBatchId = 0L
        database.withTransaction {
            for (component in composition) {
                // Вычисление размера списания
                val requiredAmount = component.amountPerUnit * batchSize
                // Списание с той партии, где меньше срок годности
                consumeFromBatches(component.idIngredient, requiredAmount)
                // Запись в журнал о списании
                database.returnConsumptionLogDao().insertNewLog(
                    ConsumptionLogEntity(
                        idIngredient = component.idIngredient,
                        timestamp = now,
                        amount = requiredAmount,
                        reason = "consume_recipe",
                        idRecipe = recipeId,
                        batchSize = batchSize,
                        idEmployee = employeeId
                    )
                )
            }

            // Создание партии готовых блюд — именно она попадает на экран DishBatchScreen
            dishBatchId = database.returnDishBatchDao().insertNewBatch(
                DishBatchEntity(
                    idDish = recipeId, // в текущей схеме idDish = id рецепта
                    idEmployee = employeeId,
                    quantity = batchSize,
                    madeAt = now,
                    expiresAt = now + dishShelfLifeMs,
                    status = Status.ACTIVE,
                    basePriceKopecks = recipe.priceKopecks
                )
            )
        }

        var reportPath: String? = null
        var reportError: String? = null
        val writer = reportWriter
        if (writer != null) {
            val rows = composition.map { component ->
                ReportRow(
                    ingredient = component.idIngredient.toString(),
                    amount = component.amountPerUnit * batchSize,
                    timestamp = now
                )
            }
            when (val reportResult = writer.write(rows)) {
                is ReportWriteResult.Ok -> reportPath = reportResult.path
                is ReportWriteResult.Error -> reportError = reportResult.message
            }
        }

        logAudit(
            actorId = employeeId,
            action = "MAKE_DISH",
            payload = cookPayload(recipe.dishName, batchSize, dishBatchId, reportPath)
        )

        return ConsumeResult.Success(reportPath = reportPath, reportError = reportError)
    }

    private fun startOfDayMillis(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun cookPayload(
        dishName: String,
        batchSize: Int,
        dishBatchId: Long,
        reportPath: String?
    ): String {
        val reportPart = reportPath
            ?.substringAfterLast('/')
            ?.let { ", отчёт $it" }
            ?: ""
        return "Приготовлено «$dishName»: $batchSize порций, партия #$dishBatchId$reportPart"
    }

    private suspend fun logAudit(actorId: Long, action: String, payload: String) {
        val audit = auditApi ?: return
        try {
            audit.logAction(actorId, action, payload)
        } catch (e: SQLException) {
            Log.e("WarehouseDiag", "Аудит не записан: ${e.message}")
        }
    }

    private suspend fun findMissingIngredients(
        composition: List<RecipeIngredientEntity>,
        batchSize: Int
    ): List<MissingIngredient> {
        val missing = mutableListOf<MissingIngredient>()
        val now = System.currentTimeMillis()

        for (component in composition) {
            // Расчет необходимого числа ингредиентов
            val requiredAmount = component.amountPerUnit * batchSize
            val availableAmount = usableStock(
                database.returnIngredientBatchDao().getAllBatches(component.idIngredient),
                now
            )
            if (availableAmount < requiredAmount) {
                // Информация об ингредиенте для отображения информации пользователю
                val ingredient = database.returnIngredientDao()
                    .getIngredientById(component.idIngredient)

                val ingredientName: String
                val ingredientUnit: String
                if (ingredient != null) {
                    ingredientName = ingredient.name
                    ingredientUnit = ingredient.unit
                } else {
                    ingredientName = "неизвестный ингредиент"
                    ingredientUnit = ""
                }

                missing.add(
                    MissingIngredient(
                        ingredientId = component.idIngredient,
                        name = ingredientName,
                        missingAmount = requiredAmount - availableAmount,
                        unit = ingredientUnit
                    )
                )
            }
        }

        return missing
    }

    //  Списание со склада
    private suspend fun consumeFromBatches(ingredientId: Long, amount: Double) {
        // Количество для списания
        var remaining = amount
        val batches = usableBatches(
            database.returnIngredientBatchDao().getAllBatches(ingredientId),
            System.currentTimeMillis()
        )
        val batchDao = database.returnIngredientBatchDao()

        for (batch in batches) {
            // Выход из цикла по окончанию списания
            if (remaining <= 0.0) {
                break
            }
            // Сравнение количества в партии и количества для списания
            val takeFromBatch = minOf(batch.remainingVolume, remaining)
            batchDao.decreaseBatchVolume(batch.idBatch, takeFromBatch)
            remaining -= takeFromBatch
        }
    }
}