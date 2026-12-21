package com.kitchino.app.warehouse

import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import com.kitchino.app.warehouse.domain.ConsumeIngredientsUseCase
import com.kitchino.app.warehouse.domain.ConsumptionReportWriter
import com.kitchino.app.warehouse.domain.DeleteIngredientUseCase
import com.kitchino.app.warehouse.domain.DeleteRecipeUseCase
import com.kitchino.app.warehouse.domain.ForecastUseCase
import com.kitchino.app.warehouse.domain.SaveRecipeUseCase
import com.kitchino.app.warehouse.domain.WarehouseApiImpl
import com.kitchino.app.warehouse.domain.WarehouseLimits
import com.kitchino.app.warehouse.domain.WriteOffExpiredUseCase
import java.io.File


class WarehouseDependencies(
    private val database: AppDatabase,
    employeeApi: EmployeeApi,
    auditApi: AuditApi,
    reportDir: File? = null,
    publishReport: ((File) -> String?)? = null,
    val limits: WarehouseLimits = WarehouseLimits.DEFAULT
) {
    // DAO склада
    val repository: WarehouseRepository = WarehouseRepository(
        ingredientDao = database.returnIngredientDao(),
        ingredientBatchDao = database.returnIngredientBatchDao(),
        recipeDao = database.returnRecipeDao(),
        consumptionLogDao = database.returnConsumptionLogDao(),
        referenceDao = database.returnReferenceDao(),
        ingredientCategoryDao = database.returnIngredientCategoryDao()
    )

    val writeOffExpiredUseCase: WriteOffExpiredUseCase =
        WriteOffExpiredUseCase(database)

    val consumeIngredientsUseCase: ConsumeIngredientsUseCase =
        ConsumeIngredientsUseCase(
            database = database,
            employeeApi = employeeApi,
            reportWriter = reportDir?.let { dir ->
                ConsumptionReportWriter(
                    reportDir = dir,
                    onPublished = { file -> publishReport?.invoke(file) }
                )
            },
            auditApi = auditApi,
            writeOffExpired = writeOffExpiredUseCase,
            limits = limits
        )

    // Прогноз по ингредиентам
    val forecastUseCase: ForecastUseCase =
        ForecastUseCase(repository)

    // Реализация контракта для других модулей (партии, сотрудники)
    val warehouseApi = WarehouseApiImpl(
        consumeIngredientsUseCase = consumeIngredientsUseCase,
        repository = repository
    )

    val saveRecipeUseCase: SaveRecipeUseCase = SaveRecipeUseCase(
        database = database,
        employeeApi = employeeApi,
        auditApi = auditApi
    )

    val deleteRecipeUseCase: DeleteRecipeUseCase = DeleteRecipeUseCase(
        database = database,
        employeeApi = employeeApi,
        auditApi = auditApi
    )

    val deleteIngredientUseCase: DeleteIngredientUseCase = DeleteIngredientUseCase(
        database = database,
        employeeApi = employeeApi,
        auditApi = auditApi
    )

}