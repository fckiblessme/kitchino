package com.kitchino.app

import android.os.StrictMode
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.kitchino.app.audit.AuditEventSender
import com.kitchino.app.auth.AuthViewModel
import com.kitchino.app.auth.PinHasher
import com.kitchino.app.employee.data.TrainingCardEntity
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountDecisionProvider
import com.kitchino.app.dishbatch.domain.ExpiryDiscountDecision
import com.kitchino.app.dishbatch.ui.DishBatchViewModel
import com.kitchino.app.dishbatch.ui.DishBatchViewModelFactory
import com.kitchino.app.employee.EmployeeDependencies
import com.kitchino.app.employee.data.EmployeeEntity
import com.kitchino.app.employee.data.Role
import com.kitchino.app.navigation.AppNavHost
import com.kitchino.app.ui.theme.KitchinoTheme
import com.kitchino.app.warehouse.WarehouseDependencies
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity
import com.kitchino.app.warehouse.data.entity.IngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import kotlinx.coroutines.launch
import com.kitchino.app.BuildConfig
import com.kitchino.app.dishbatch.domain.VelocityDiscountDecision
import com.kitchino.app.employee.service.AuditService
import com.kitchino.app.navigation.AppNavHost
import android.os.Environment
import com.kitchino.app.warehouse.data.WarehouseConfigFileSource
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity
import java.io.File
import com.kitchino.app.warehouse.report.ReportPublisher



class MainActivity : ComponentActivity() {
    private val database by lazy { AppDatabase.getDatabase(this) }
    private val employeeDependencies by lazy { EmployeeDependencies(database) }
    private val authViewModel: AuthViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AuthViewModel(database.returnEmployeeDao(), employeeDependencies.repository) as T
        }
    }

    private val dishBatchViewModel: DishBatchViewModel by viewModels {
        val config = DiscountConfigFileSource(File(filesDir, "discounts.conf")).load()
        if (config.warning != null) {
            Toast.makeText(applicationContext, config.warning, Toast.LENGTH_LONG).show()
        }
        val decisionProvider: DiscountDecisionProvider = ExpiryDiscountDecision(config.thresholds)
        DishBatchViewModelFactory(
            database.returnDishBatchDao(),
            database.returnDiscountDecisionDao(),
            database.returnSalesLogDao(),
            decisionProvider,
            employeeDependencies.auditApi,
            employeeDependencies.employeeApi,
            database.returnRecipeDao(),
            database.returnEmployeeDao(),
            AuditEventSender(applicationContext), database
        )
    }

    private val warehouseDependencies by lazy {
        val warehouseConfig = WarehouseConfigFileSource(File(filesDir, "warehouse.conf")).load()
        if (warehouseConfig.warning != null) {
            Toast.makeText(applicationContext, warehouseConfig.warning, Toast.LENGTH_LONG).show()
        }
        WarehouseDependencies(
            database = database,
            employeeApi = employeeDependencies.employeeApi,
            auditApi = employeeDependencies.auditApi,
            reportDir = reportDirectory(),
            publishReport = { file ->
                ReportPublisher.publish(applicationContext, file)?.displayPath
            },
            limits = warehouseConfig.limits
        )
    }

    private fun reportDirectory(): File {
        val base = getExternalFilesDir(null) ?: filesDir
        return File(base, "reports")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("Kitchino", "Запуск: версия ${BuildConfig.VERSION_NAME} " +
                "(${BuildConfig.BUILD_TYPE}), SHA ${BuildConfig.GIT_SHA}")
        enableEdgeToEdge()

        val serviceIntent = Intent(this, AuditService::class.java)
        startService(serviceIntent)

        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedSqlLiteObjects()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build()
        )

        lifecycleScope.launch {
            val employeeDao = database.returnEmployeeDao()
            if (employeeDao.findByName("admin") == null) {
                employeeDao.insertEmployee(
                    EmployeeEntity(
                        name = "admin",
                        role = Role.MANAGER,
                        pinHash = "\$2a\$10\$kA5Q6W7MgwBzbspxdI5g2urbnhfF2KhO7MfgFikUrG2GqZh9exy3m"
                    )
                )
                Log.d("Auth", "Создан менеджер admin/0000")
            }


            val ingredientDao = database.returnIngredientDao()
            val batchDao = database.returnIngredientBatchDao()
            val recipeDao = database.returnRecipeDao()

            if (ingredientDao.getIngredientsByIds(listOf(1L)).isEmpty()) {
                val potatoId = ingredientDao.insertNewIngredient(
                    IngredientEntity(name = "Картофель", unit = "г", leadTimeDays = 2)
                )
                val beefId = ingredientDao.insertNewIngredient(
                    IngredientEntity(name = "Говядина", unit = "г", leadTimeDays = 3)
                )

                val now = System.currentTimeMillis()
                batchDao.insertNewBatch(IngredientBatchEntity(
                    idIngredient = potatoId, initialVolume = 10000.0,
                    remainingVolume = 10000.0, receivedAt = now,
                    expirationDate = now + 10 * 86400000L, supplyPricePerUnit = 0.05
                ))
                batchDao.insertNewBatch(IngredientBatchEntity(
                    idIngredient = beefId, initialVolume = 5000.0,
                    remainingVolume = 5000.0, receivedAt = now,
                    expirationDate = now + 5 * 86400000L, supplyPricePerUnit = 0.45
                ))

                val recipeId = recipeDao.insertNewRecipe(
                    RecipeEntity(dishName = "Борщ", description = "Классический суп")
                )
                recipeDao.insertRecipeComposition(listOf(
                    RecipeIngredientEntity(recipeId, potatoId, 200.0),
                    RecipeIngredientEntity(recipeId, beefId, 150.0)
                ))
                recipeDao.insertRecipeSteps(
                    listOf(
                        "Промыть и нарезать картофель кубиками.",
                        "Залить говядину водой и варить 1,5–2 часа на медленном огне.",
                        "Добавить картофель за 15–20 минут до готовности.",
                        "В конце добавить кислинку — лимон или уксус — и дать настояться."
                    ).mapIndexed { index, text ->
                        RecipeStepEntity(idRecipe = recipeId, stepNumber = index + 1, text = text)
                    }
                )
            }
            recipeDao.getAllRecipesOnce().forEach { recipe ->
                if (recipe.dishName == "Борщ" && recipeDao.getRecipeSteps(recipe.idRecipe).isEmpty()) {
                    recipeDao.insertRecipeSteps(
                        listOf(
                            "Промыть и нарезать картофель кубиками.",
                            "Залить говядину водой и варить 1,5–2 часа на медленном огне.",
                            "Добавить картофель за 15–20 минут до готовности.",
                            "В конце добавить кислинку — лимон или уксус — и дать настояться."
                        ).mapIndexed { index, text ->
                            RecipeStepEntity(idRecipe = recipe.idRecipe, stepNumber = index + 1, text = text)
                        }
                    )
                }
            }
        }

        setContent {
            KitchinoTheme {
                val navController = rememberNavController()
                AppNavHost(
                    navController = navController,
                    dishBatchViewModel = dishBatchViewModel,
                    warehouseDependencies = warehouseDependencies,
                    employeeDependencies = employeeDependencies,
                    onLogout = { authViewModel.reset() }
                )
            }
        }
    }
}