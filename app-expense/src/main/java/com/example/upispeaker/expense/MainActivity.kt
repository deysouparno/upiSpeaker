package com.example.upispeaker.expense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.ui.components.UpiBottomBar
import com.example.upispeaker.core.ui.navigation.defaultEnterTransition
import com.example.upispeaker.core.ui.navigation.defaultExitTransition
import com.example.upispeaker.core.ui.navigation.defaultPopEnterTransition
import com.example.upispeaker.core.ui.navigation.defaultPopExitTransition
import com.example.upispeaker.core.ui.navigation.modalEnterTransition
import com.example.upispeaker.core.ui.navigation.modalExitTransition
import com.example.upispeaker.core.ui.navigation.navigateToTab
import com.example.upispeaker.core.ui.screens.AddManualTransactionScreen
import com.example.upispeaker.core.ui.screens.AddTransactionOptionSheet
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
import com.example.upispeaker.expense.navigation.AddManualRoute
import com.example.upispeaker.expense.navigation.CategoryDetailRoute
import com.example.upispeaker.expense.navigation.ExpenseHistoryRoute
import com.example.upispeaker.expense.navigation.ExpenseHomeRoute
import com.example.upispeaker.expense.navigation.MonthDetailRoute
import com.example.upispeaker.expense.navigation.SmsImportRoute
import com.example.upispeaker.expense.navigation.TransactionInspectorRoute
import com.example.upispeaker.expense.ui.screens.AiSpendSummaryScreen
import com.example.upispeaker.expense.ui.screens.CategoryDetailScreen
import com.example.upispeaker.expense.ui.screens.HistoryScreen
import com.example.upispeaker.expense.ui.screens.HomeScreen
import com.example.upispeaker.expense.ui.screens.SmsImportScreen
import com.example.upispeaker.expense.ui.screens.TransactionInspectorScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            UpiSpeakerTheme {
                MainApp()
            }
        }
    }
}

@Composable
fun MainApp() {
    val navController = rememberNavController()
    val vm: TransactionViewModel = viewModel()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val customCategories by vm.customCategories.collectAsStateWithLifecycle()
    val reviewCandidates by vm.reviewCandidates.collectAsStateWithLifecycle()

    // AICore refuses inference from a non-foreground process, so the AI queue is only
    // drained between ON_RESUME and ON_PAUSE.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.setForeground(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.setForeground(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var addSheetOpen by remember { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = destination?.hasRoute(ExpenseHomeRoute::class) == true ||
        destination?.hasRoute(ExpenseHistoryRoute::class) == true
    val selectedTab = if (destination?.hasRoute(ExpenseHistoryRoute::class) == true) 1 else 0

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // Root-level host: Undo survives popping back to Home or History.
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                UpiBottomBar(
                    selected = selectedTab,
                    onSelect = { index ->
                        navController.navigateToTab(
                            if (index == 0) ExpenseHomeRoute else ExpenseHistoryRoute
                        )
                    },
                    onAddClick = { addSheetOpen = true },
                    addSheetOpen = addSheetOpen
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ExpenseHomeRoute,
            modifier = Modifier.padding(innerPadding),
            enterTransition = { defaultEnterTransition() },
            exitTransition = { defaultExitTransition() },
            popEnterTransition = { defaultPopEnterTransition() },
            popExitTransition = { defaultPopExitTransition() }
        ) {
            composable<ExpenseHomeRoute> {
                HomeScreen(
                    transactions = transactions,
                    onViewAll = { navController.navigateToTab(ExpenseHistoryRoute) },
                    onOpenSpendSummary = {
                        navController.navigate(MonthDetailRoute(YearMonth.now().toString()))
                    },
                    onTransactionClick = {
                        navController.navigate(TransactionInspectorRoute(it.id))
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<ExpenseHistoryRoute> {
                HistoryScreen(
                    modifier = Modifier.fillMaxSize(),
                    vm = vm,
                    onMonthClick = {
                        navController.navigate(MonthDetailRoute(it.toString()))
                    },
                    onTransactionClick = {
                        navController.navigate(TransactionInspectorRoute(it.id))
                    }
                )
            }

            composable<MonthDetailRoute> { entry ->
                val route = entry.toRoute<MonthDetailRoute>()
                AiSpendSummaryScreen(
                    month = YearMonth.parse(route.yearMonth),
                    transactions = transactions,
                    onBack = { navController.popBackStack() },
                    onCategoryClick = {
                        navController.navigate(
                            CategoryDetailRoute(route.yearMonth, it.name)
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<CategoryDetailRoute> { entry ->
                val route = entry.toRoute<CategoryDetailRoute>()
                val category = TransactionCategory.entries
                    .firstOrNull { it.name == route.categoryName }
                    ?: TransactionCategory.MISCELLANEOUS
                CategoryDetailScreen(
                    month = YearMonth.parse(route.yearMonth),
                    category = category,
                    transactions = transactions,
                    onBack = { navController.popBackStack() },
                    onTransactionClick = {
                        navController.navigate(TransactionInspectorRoute(it.id))
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<SmsImportRoute> {
                SmsImportScreen(
                    onBack = { navController.popBackStack() },
                    transactions = transactions,
                    reviewCandidates = reviewCandidates,
                    onConfirmReview = { candidate, amount, direction ->
                        vm.confirmReview(candidate, amount, direction)
                    },
                    onDismissReview = vm::dismissReview,
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<AddManualRoute> { entry ->
                val route = entry.toRoute<AddManualRoute>()
                val editing = route.editingTransactionId?.let { id ->
                    transactions.firstOrNull { it.id == id }
                }
                AddManualTransactionScreen(
                    type = TransactionDirection.entries
                        .firstOrNull { it.name == route.direction }
                        ?: TransactionDirection.DEBIT,
                    onBack = { navController.popBackStack() },
                    onSave = { transaction ->
                        if (editing != null) {
                            vm.updateTransaction(transaction)
                        } else {
                            vm.addTransaction(transaction)
                        }
                        navController.popBackStack()
                    },
                    editingTransaction = editing,
                    customCategories = customCategories,
                    onCreateCustomCategory = vm::createCustomCategory,
                    onDeleteCustomCategory = vm::deleteCustomCategory,
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<TransactionInspectorRoute>(
                enterTransition = { modalEnterTransition() },
                exitTransition = { modalExitTransition() },
                popEnterTransition = { modalEnterTransition() },
                popExitTransition = { modalExitTransition() }
            ) { entry ->
                val route = entry.toRoute<TransactionInspectorRoute>()
                val transaction = transactions.firstOrNull { it.id == route.transactionId }
                if (transaction != null) {
                    TransactionInspectorScreen(
                        transaction = transaction,
                        onBack = { navController.popBackStack() },
                        onRerunAi = { vm.rerunAi(it) },
                        onSave = { amount, merchantName, category, remember ->
                            vm.saveManualCategorization(
                                transaction.copy(amount = amount, isEdited = true),
                                merchantName,
                                category,
                                remember
                            )
                            navController.popBackStack()
                        },
                        onDelete = { deleted ->
                            vm.softDeleteTransaction(deleted.id)
                            navController.popBackStack()
                            scope.launch {
                                // Five seconds to undo, then the snackbar goes away.
                                val dismissJob = launch {
                                    delay(5_000)
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                }
                                val result = snackbarHostState.showSnackbar(
                                    message = "Payment removed",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Indefinite
                                )
                                dismissJob.cancel()
                                if (result == SnackbarResult.ActionPerformed) {
                                    vm.restoreTransaction(deleted.id)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (addSheetOpen) {
        AddTransactionOptionSheet(
            onDismiss = { addSheetOpen = false },
            onSelect = { type ->
                addSheetOpen = false
                navController.navigate(AddManualRoute(direction = type.name))
            },
            onImportSms = {
                addSheetOpen = false
                navController.navigate(SmsImportRoute)
            }
        )
    }
}
