package com.example.upispeaker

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.ui.components.UpiBottomBar
import com.example.upispeaker.core.ui.navigation.defaultEnterTransition
import com.example.upispeaker.core.ui.navigation.defaultExitTransition
import com.example.upispeaker.core.ui.navigation.defaultPopEnterTransition
import com.example.upispeaker.core.ui.navigation.defaultPopExitTransition
import com.example.upispeaker.core.ui.navigation.modalEnterTransition
import com.example.upispeaker.core.ui.navigation.modalExitTransition
import com.example.upispeaker.core.ui.navigation.navigateToTab
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
import com.example.upispeaker.feature.qr.QrViewModel
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import com.example.upispeaker.feature.qr.ui.QrEditorSheet
import com.example.upispeaker.navigation.SpeakerAddManualRoute
import com.example.upispeaker.navigation.SpeakerHistoryRoute
import com.example.upispeaker.navigation.SpeakerHomeRoute
import com.example.upispeaker.navigation.SpeakerSmsImportRoute
import com.example.upispeaker.navigation.SpeakerSmsPasteRoute
import com.example.upispeaker.navigation.SpeakerStatsRoute
import com.example.upispeaker.navigation.SpeakerTransactionDetailRoute
import com.example.upispeaker.core.ui.screens.AddManualTransactionScreen
import com.example.upispeaker.core.ui.screens.AddTransactionOptionSheet
import com.example.upispeaker.ui.screens.CollectionStatsScreen
import com.example.upispeaker.ui.screens.HistoryScreen
import com.example.upispeaker.ui.screens.HomeScreen
import com.example.upispeaker.ui.screens.SmsImportScreen
import com.example.upispeaker.ui.screens.SmsPasteScreen
import com.example.upispeaker.ui.screens.TransactionDetailSheet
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
    val qrVm: QrViewModel = viewModel()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val customCategories by vm.customCategories.collectAsStateWithLifecycle()
    val reviewCandidates by vm.reviewCandidates.collectAsStateWithLifecycle()
    val learnedSmsRules by vm.learnedSmsRules.collectAsStateWithLifecycle()
    val qrProfiles by qrVm.profiles.collectAsStateWithLifecycle()

    // In-place sheets stay overlays; they are not destinations.
    var addSheetOpen by remember { mutableStateOf(false) }
    var qrEditorOpen by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<QrProfileEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = destination?.hasRoute(SpeakerHomeRoute::class) == true ||
        destination?.hasRoute(SpeakerHistoryRoute::class) == true
    val selectedTab = if (destination?.hasRoute(SpeakerHistoryRoute::class) == true) 1 else 0

    val openQrEditor: (QrProfileEntity?) -> Unit = { profile ->
        editingProfile = profile
        qrEditorOpen = true
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // Root-level host: quick-mute and Undo survive page changes.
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
                            if (index == 0) SpeakerHomeRoute else SpeakerHistoryRoute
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
            startDestination = SpeakerHomeRoute,
            modifier = Modifier.padding(innerPadding),
            enterTransition = { defaultEnterTransition() },
            exitTransition = { defaultExitTransition() },
            popEnterTransition = { defaultPopEnterTransition() },
            popExitTransition = { defaultPopExitTransition() }
        ) {
            composable<SpeakerHomeRoute> {
                HomeScreen(
                    transactions = transactions,
                    qrProfiles = qrProfiles,
                    snackbarHostState = snackbarHostState,
                    onAddQr = { openQrEditor(null) },
                    onEditQr = { openQrEditor(it) },
                    onViewAll = { navController.navigateToTab(SpeakerHistoryRoute) },
                    onOpenStats = { navController.navigate(SpeakerStatsRoute()) },
                    onTransactionClick = {
                        navController.navigate(SpeakerTransactionDetailRoute(it.id))
                    },
                    reviewCandidates = reviewCandidates,
                    onConfirmReview = vm::confirmSuggestedReview,
                    onDismissReview = vm::dismissReview,
                    onOpenReview = { navController.navigate(SpeakerSmsImportRoute) },
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<SpeakerHistoryRoute> {
                HistoryScreen(
                    modifier = Modifier.fillMaxSize(),
                    vm = vm,
                    onTransactionClick = {
                        navController.navigate(SpeakerTransactionDetailRoute(it.id))
                    },
                    reviewCandidates = reviewCandidates,
                    onConfirmReview = vm::confirmSuggestedReview,
                    onDismissReview = vm::dismissReview,
                    onOpenReview = { navController.navigate(SpeakerSmsImportRoute) }
                )
            }

            composable<SpeakerAddManualRoute> { entry ->
                val route = entry.toRoute<SpeakerAddManualRoute>()
                val editing = route.editingTransactionId?.let { id ->
                    transactions.firstOrNull { it.id == id }
                }
                val direction = TransactionDirection.entries
                    .firstOrNull { it.name == route.direction }
                    ?: TransactionDirection.DEBIT
                AddManualTransactionScreen(
                    type = direction,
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

            composable<SpeakerSmsImportRoute> {
                SmsImportScreen(
                    onBack = { navController.popBackStack() },
                    onPasteSms = { navController.navigate(SpeakerSmsPasteRoute) },
                    transactions = transactions,
                    reviewCandidates = reviewCandidates,
                    learnedRules = learnedSmsRules,
                    onConfirmReview = { candidate, amount, direction, remember ->
                        vm.confirmReview(candidate, amount, direction, remember) {}
                    },
                    onDismissReview = vm::dismissReview,
                    onRememberSender = vm::rememberSender,
                    onDeleteLearnedRule = vm::deleteLearnedRule,
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<SpeakerSmsPasteRoute> {
                SmsPasteScreen(
                    onBack = { navController.popBackStack() },
                    onAddPayment = { draft, onResult ->
                        vm.addPastedSms(draft, onResult)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            composable<SpeakerStatsRoute>(
                enterTransition = { modalEnterTransition() },
                exitTransition = { modalExitTransition() },
                popEnterTransition = { modalEnterTransition() },
                popExitTransition = { modalExitTransition() }
            ) { entry ->
                val route = entry.toRoute<SpeakerStatsRoute>()
                CollectionStatsScreen(
                    transactions = transactions,
                    onBack = { navController.popBackStack() },
                    yearMonth = route.yearMonth?.let { YearMonth.parse(it) }
                )
            }

            composable<SpeakerTransactionDetailRoute>(
                enterTransition = { modalEnterTransition() },
                exitTransition = { modalExitTransition() },
                popEnterTransition = { modalEnterTransition() },
                popExitTransition = { modalExitTransition() }
            ) { entry ->
                val route = entry.toRoute<SpeakerTransactionDetailRoute>()
                val transaction = transactions.firstOrNull { it.id == route.transactionId }
                if (transaction != null) {
                    TransactionDetailSheet(
                        transaction = transaction,
                        onDismiss = { navController.popBackStack() },
                        onEdit = { edited ->
                            navController.navigate(
                                SpeakerAddManualRoute(edited.direction, edited.id)
                            ) {
                                popUpTo<SpeakerTransactionDetailRoute> { inclusive = true }
                            }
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
                        },
                        onSplit = { merged ->
                            vm.splitMergedTransaction(merged)
                            navController.popBackStack()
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
                navController.navigate(SpeakerAddManualRoute(direction = type.name))
            },
            onImportSms = {
                addSheetOpen = false
                navController.navigate(SpeakerSmsImportRoute)
            },
            onPasteSms = {
                addSheetOpen = false
                navController.navigate(SpeakerSmsPasteRoute)
            },
            onAddQr = {
                addSheetOpen = false
                openQrEditor(null)
            }
        )
    }

    if (qrEditorOpen) {
        QrEditorSheet(
            profile = editingProfile,
            onDismiss = { qrEditorOpen = false },
            onSave = { draft ->
                qrVm.save(editingProfile, draft)
                qrEditorOpen = false
            },
            onDelete = { profile ->
                qrVm.delete(profile)
                qrEditorOpen = false
            },
            onSetPrimary = { profile ->
                qrVm.setPrimary(profile)
                editingProfile = profile.copy(isPrimary = true)
            }
        )
    }
}
