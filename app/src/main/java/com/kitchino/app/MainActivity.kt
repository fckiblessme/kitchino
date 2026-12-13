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
import com.kitchino.app.employee.data.EmployeeEntity
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountDecisionProvider
import com.kitchino.app.dishbatch.domain.ExpiryDiscountDecision
import com.kitchino.app.dishbatch.ui.DishBatchViewModel
import com.kitchino.app.dishbatch.ui.DishBatchViewModelFactory
import com.kitchino.app.employee.EmployeeDependencies
import com.kitchino.app.employee.data.Role
import com.kitchino.app.navigation.AppNavHost
import com.kitchino.app.ui.theme.KitchinoTheme
import com.kitchino.app.warehouse.WarehouseDependencies
import com.kitchino.app.warehouse.data.WarehouseConfigFileSource
import com.kitchino.app.warehouse.data.seed.RecipeSeeder
import kotlinx.coroutines.launch
import com.kitchino.app.BuildConfig
import com.kitchino.app.employee.service.AuditService
import com.kitchino.app.warehouse.data.RecipeImages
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

            val seedReport = RecipeSeeder(applicationContext, database).seedMissing()
            Log.d("Seed", seedReport.summary())

            val keep = database.returnRecipeDao().getAllRecipesOnce()
                .mapNotNull { it.imagePath }
                .toSet()
            val removed = RecipeImages.deleteOrphans(applicationContext, keep)
            if (removed > 0) {
                Log.d("Images", "Удалено файлов без ссылок из базы: $removed")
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