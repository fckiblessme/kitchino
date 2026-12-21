package com.kitchino.app.navigation


import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.kitchino.app.auth.AuthViewModel
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.dishbatch.ui.DishBatchScreen
import com.kitchino.app.dishbatch.ui.DishBatchViewModel
import com.kitchino.app.employee.EmployeeDependencies
import com.kitchino.app.employee.data.Role
import com.kitchino.app.employee.domain.Action
import com.kitchino.app.employee.ui.CookingGuideScreen
import com.kitchino.app.employee.ui.CookingGuideViewModel
import com.kitchino.app.employee.ui.CookingGuideViewModelFactory
import com.kitchino.app.employee.ui.audit.AuditScreen
import com.kitchino.app.employee.ui.audit.AuditViewModel
import com.kitchino.app.employee.ui.audit.AuditViewModelFactory
import com.kitchino.app.employee.ui.management.EmployeeManagementScreen
import com.kitchino.app.employee.ui.management.EmployeeManagementViewModel
import com.kitchino.app.employee.ui.management.EmployeeManagementViewModelFactory
import com.kitchino.app.ui.LoginScreen
import com.kitchino.app.ui.MenuScreen
import com.kitchino.app.ui.RegistrationScreen
import com.kitchino.app.ui.StartScreen
import com.kitchino.app.ui.SubScreen
import com.kitchino.app.warehouse.WarehouseDependencies
import com.kitchino.app.warehouse.ui.ingredients.IngredientsScreen
import com.kitchino.app.warehouse.ui.ingredients.IngredientsViewModel
import com.kitchino.app.warehouse.ui.ingredients.IngredientsViewModelFactory
import com.kitchino.app.warehouse.ui.recipes.MakeDishViewModel
import com.kitchino.app.warehouse.ui.recipes.MakeDishViewModelFactory
import com.kitchino.app.warehouse.ui.recipes.RecipeEditorScreen
import com.kitchino.app.warehouse.ui.recipes.RecipeEditorViewModel
import com.kitchino.app.warehouse.ui.recipes.RecipeEditorViewModelFactory
import com.kitchino.app.warehouse.ui.recipes.RecipesScreen
import com.kitchino.app.warehouse.ui.recipes.RecipesViewModel
import com.kitchino.app.warehouse.ui.recipes.RecipesViewModelFactory
import com.kitchino.app.warehouse.ui.history.ConsumptionHistoryScreen
import com.kitchino.app.warehouse.ui.history.ConsumptionHistoryViewModel
import com.kitchino.app.warehouse.ui.history.ConsumptionHistoryViewModelFactory
import com.kitchino.app.warehouse.ui.recipes.RecipesActions

@Composable
fun AppNavHost(
    navController: NavHostController,
    dishBatchViewModel: DishBatchViewModel,
    warehouseDependencies: WarehouseDependencies,
    employeeDependencies: EmployeeDependencies,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }

    val authViewModel: AuthViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                val dao = AppDatabase.getDatabase(context).returnEmployeeDao()
                return AuthViewModel(dao, employeeDependencies.repository) as T
            }
        }
    )

    val authState by authViewModel.state.collectAsState()
    val currentUser = (authState as? AuthViewModel.State.LoggedIn)?.user
    val canEditRecipes = currentUser?.role == Role.MANAGER
    LaunchedEffect(authState) {
        val s = authState
        if (s is AuthViewModel.State.LoggedIn) {
            employeeDependencies.sessionManager.set(s.user)
        } else {
            employeeDependencies.sessionManager.clear()
        }
    }

    NavHost(
        navController = navController,
        startDestination = Destination.StartScreen.route
    ) {
        composable(Destination.StartScreen.route) {
            StartScreen(
                onLoginClick = {
                    navController.navigate(Destination.LoginScreen.route)
                },
                onRegisterClick = {
                    navController.navigate(Destination.RegistrationScreen.route)
                }
            )
        }

        composable(Destination.LoginScreen.route) {
            LoginScreen(
                viewModel = authViewModel,
                onMenuClick = {
                    navController.navigate(Destination.MenuScreen.route) {
                        popUpTo(Destination.StartScreen.route) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Destination.RegistrationScreen.route) {
            RegistrationScreen(
                viewModel = authViewModel,
                onMenuClick = {
                    navController.navigate(Destination.MenuScreen.route) {
                        popUpTo(Destination.StartScreen.route) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Destination.MenuScreen.route) {
            MenuScreen(
                viewModel = authViewModel,
                onActionClick = { action ->
                    when (action) {
                        Action.MAKE_DISH ->
                            navController.navigate(Destination.Recipes.route)
                        Action.EDIT_RECIPE ->
                            navController.navigate(Destination.editorRoute(0L))
                        Action.WRITE_OFF_PRODUCTS ->
                            navController.navigate(Destination.IngredientsScreen.route)
                        Action.APPLICATION_DISCOUNT ->
                            navController.navigate(Destination.DishBatchScreen.route)
                        Action.VIEW_AUDIT -> navController.navigate(Destination.AuditScreen.route)
                        Action.EMPLOYEE_MANAGEMENT -> navController.navigate(Destination.EmployeeManagementScreen.route)

                    }
                },
                onHistoryClick = {
                    navController.navigate(Destination.ConsumptionHistoryScreen.route)
                },
                onLogout = {
                    onLogout()
                    authViewModel.reset()
                    navController.navigate(Destination.StartScreen.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Destination.DishBatchScreen.route) {
            SubScreen(title = "Партии блюд", onBack = { navController.popBackStack() }) {
                DishBatchScreen(viewModel = dishBatchViewModel)
            }
        }

        composable(Destination.IngredientsScreen.route) {
            SubScreen(title = "Склад", onBack = { navController.popBackStack() }) {
                val vm: IngredientsViewModel = viewModel(
                    factory = IngredientsViewModelFactory(
                        repository = warehouseDependencies.repository,
                        forecastUseCase = warehouseDependencies.forecastUseCase,
                        writeOffExpired = warehouseDependencies.writeOffExpiredUseCase,
                        limits = warehouseDependencies.limits,
                        deleteIngredientUseCase = warehouseDependencies.deleteIngredientUseCase
                    )
                )
                val state by vm.uiState.collectAsState()
                IngredientsScreen(uiState = state, viewModel = vm)
            }
        }

        composable(Destination.ConsumptionHistoryScreen.route) {
            SubScreen(title = "История ингредиентов", onBack = { navController.popBackStack() }) {
                val historyVm: ConsumptionHistoryViewModel = viewModel(
                    factory = ConsumptionHistoryViewModelFactory(
                        repository = warehouseDependencies.repository
                    )
                )
                val rows by historyVm.rows.collectAsState()
                ConsumptionHistoryScreen(rows = rows)
            }
        }

        composable(Destination.Recipes.route) {
            SubScreen(title = "Рецепты", onBack = { navController.popBackStack() }) {
                val recipesVm: RecipesViewModel = viewModel(
                    factory = RecipesViewModelFactory(
                        repository = warehouseDependencies.repository
                    )
                )
                val makeDishVm: MakeDishViewModel = viewModel(
                    factory = MakeDishViewModelFactory(
                        warehouseApi = warehouseDependencies.warehouseApi
                    )
                )
                val state by recipesVm.uiState.collectAsState()
                RecipesScreen(
                    uiState = state,
                    makeDishViewModel = makeDishVm,
                    canEditRecipes = canEditRecipes,
                    actions = RecipesActions(
                        onCreateRecipe = {
                            navController.navigate(Destination.editorRoute(0L))
                        },
                        onEditRecipe = { id ->
                            navController.navigate(Destination.editorRoute(id))
                        },
                        onStartTraining = { recipeId ->
                            navController.navigate(Destination.trainingRoute(recipeId))
                        },
                        onApplyFilter = { filter ->
                            recipesVm.applyFilter(filter)
                        }
                    )
                )
            }
        }

        composable(
            route = Destination.RECIPE_EDITOR_PATTERN,
            arguments = listOf(navArgument(Destination.ARG_RECIPE_ID) { type = NavType.LongType })
        ) { backStackEntry ->
            val recipeId = backStackEntry.arguments?.getLong(Destination.ARG_RECIPE_ID) ?: 0L
            val editorTitle = if (recipeId == 0L) "Новый рецепт" else "Редактор рецепта"
            SubScreen(title = editorTitle, onBack = { navController.popBackStack() }) {
                if (!canEditRecipes) {
                    Text(
                        text = "Недостаточно прав: редактирование рецептов доступно менеджеру",
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val editorVm: RecipeEditorViewModel = viewModel(
                        factory = RecipeEditorViewModelFactory(
                            recipeId = recipeId,
                            repository = warehouseDependencies.repository,
                            saveRecipeUseCase = warehouseDependencies.saveRecipeUseCase,
                            deleteRecipeUseCase = warehouseDependencies.deleteRecipeUseCase
                        )
                    )
                    val editorState by editorVm.uiState.collectAsState()
                    RecipeEditorScreen(
                        uiState = editorState,
                        viewModel = editorVm,
                        onFinished = { navController.popBackStack() }
                    )
                }
            }
        }
        composable(Destination.AuditScreen.route) {
            SubScreen(title = "Журнал аудита", onBack = { navController.popBackStack() }) {
                val auditVm: AuditViewModel = viewModel(
                    factory = AuditViewModelFactory(
                        auditLogDao = database.returnAuditLogDao(),
                        employeeDao = database.returnEmployeeDao(),
                        sessionManager = employeeDependencies.sessionManager,
                        permissionChecker = employeeDependencies.permissionChecker
                    )
                )
                val state by auditVm.uiState.collectAsState()
                val context = androidx.compose.ui.platform.LocalContext.current
                AuditScreen(uiState = state, onSendMessage = { msg -> auditVm.sendToProcess(msg) },
                    onExportFile = { simulateError ->
                        auditVm.exportAuditToFile(context, simulateError) { result ->
                            Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                        }
                    })
            }
        }

        composable(
            route = Destination.TRAINING_SCREEN_PATTERN,
            arguments = listOf(navArgument(Destination.ARG_RECIPE_ID) { type = NavType.LongType })
        ) { backStackEntry ->
            val recipeId = backStackEntry.arguments?.getLong(Destination.ARG_RECIPE_ID) ?: 0L
            SubScreen(
                title = " Пошаговое приготовление",
                onBack = { navController.popBackStack() }) {
                val cookingVm: CookingGuideViewModel = viewModel(
                    factory = CookingGuideViewModelFactory(
                        repository = employeeDependencies.repository,
                        warehouseApi = warehouseDependencies.warehouseApi,
                        employeeId = employeeDependencies.sessionManager.currentId(),
                        recipeId = recipeId,
                        loadSteps = { id -> warehouseDependencies.repository.getRecipeSteps(id) }
                    )
                )
                CookingGuideScreen(
                    viewModel = cookingVm,
                    onFinished = {
                        Toast.makeText(
                            context,
                            "Приготовлено, ингредиенты списаны",
                            Toast.LENGTH_SHORT
                        ).show()
                        navController.popBackStack()
                    }
                )
            }
        }
        composable(Destination.EmployeeManagementScreen.route) {
            SubScreen( title = "Сотрудники", onBack = {navController.popBackStack()}) {
                val empVm: EmployeeManagementViewModel = viewModel(
                    factory = EmployeeManagementViewModelFactory(
                        employeeDao = database.returnEmployeeDao(),
                        auditApi = employeeDependencies.auditApi
                    )
                )
                val managerId = employeeDependencies.sessionManager.currentId()

                EmployeeManagementScreen(
                    viewModel = empVm,
                    currentManagerId = managerId
                )
            }


        }
    }
}