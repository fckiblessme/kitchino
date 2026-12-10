package com.kitchino.app.warehouse

import com.kitchino.app.core.contracts.EmployeeApi
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.warehouse.data.repository.WarehouseRepository
import com.kitchino.app.warehouse.domain.ConsumeIngredientsUseCase
import com.kitchino.app.warehouse.domain.DeleteRecipeUseCase
import com.kitchino.app.warehouse.domain.ForecastUseCase
import com.kitchino.app.warehouse.domain.SaveRecipeUseCase
import com.kitchino.app.warehouse.domain.WarehouseApiImpl


class WarehouseDependencies(
    private val database: AppDatabase,
    employeeApi: EmployeeApi
) {
    // DAO склада
    val repository: WarehouseRepository = WarehouseRepository(
        ingredientDao = database.returnIngredientDao(),
        ingredientBatchDao = database.returnIngredientBatchDao(),
        recipeDao = database.returnRecipeDao(),
        consumptionLogDao = database.returnConsumptionLogDao(),
        referenceDao = database.returnReferenceDao()
    )

    val consumeIngredientsUseCase: ConsumeIngredientsUseCase =
        ConsumeIngredientsUseCase(database, employeeApi)

    // Прогноз по ингредиентам
    val forecastUseCase: ForecastUseCase =
        ForecastUseCase(repository)

    // Реализация контракта для других модулей (партии, сотрудники)
    val warehouseApi = WarehouseApiImpl(
        consumeIngredientsUseCase = consumeIngredientsUseCase,
        repository = repository
    )

    val saveRecipeUseCase: SaveRecipeUseCase = SaveRecipeUseCase(database)
    val deleteRecipeUseCase: DeleteRecipeUseCase = DeleteRecipeUseCase(database)

}