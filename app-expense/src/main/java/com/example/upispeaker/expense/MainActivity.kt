package com.example.upispeaker.expense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.ui.components.UpiBottomBar
import com.example.upispeaker.core.ui.screens.AddManualTransactionScreen
import com.example.upispeaker.core.ui.screens.AddTransactionOptionSheet
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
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

/** The logical navigation stack. Only one page is visible at a time. */
private enum class PageKind { HOME, HISTORY, MONTH, CATEGORY, SMS_IMPORT, ADD_MANUAL }

private data class Page(
    val kind: PageKind,
    val month: YearMonth? = null,
    val category: TransactionCategory? = null
) {
    val depth: Int
        get() = when (kind) {
            PageKind.HOME -> 0
            PageKind.HISTORY -> 1
            PageKind.MONTH -> 2
            PageKind.CATEGORY -> 3
            PageKind.SMS_IMPORT -> 1
            PageKind.ADD_MANUAL -> 1
        }

    /** Decides slide direction: deeper pages come in from the left, back reverses it. */
    fun isForwardFrom(previous: Page): Boolean = when {
        kind == PageKind.SMS_IMPORT || kind == PageKind.ADD_MANUAL -> true
        previous.kind == PageKind.SMS_IMPORT || previous.kind == PageKind.ADD_MANUAL -> false
        else -> depth > previous.depth
    }
}

@Composable
fun MainApp() {
    var selected by remember { mutableIntStateOf(0) }
    var monthDetail by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryDetail by rememberSaveable { mutableStateOf<String?>(null) }
    var smsImportOpen by rememberSaveable { mutableStateOf(false) }
    var manualEntryType by rememberSaveable { mutableStateOf<String?>(null) }
    var addSheetOpen by remember { mutableStateOf(false) }
    var inspectedTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val vm: TransactionViewModel = viewModel()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val customCategories by vm.customCategories.collectAsStateWithLifecycle()
    // AICore refuses inference from a non-foreground process, so the AI queue is only
    // drained between ON_RESUME and ON_PAUSE — never from a background capture.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.setForeground(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.setForeground(false) }

    val detailMonth = monthDetail?.let { YearMonth.parse(it) }
    val detailCategory = categoryDetail?.let { name ->
        TransactionCategory.entries.firstOrNull { it.name == name }
    }
    val manualType = manualEntryType?.let { name ->
        TransactionDirection.entries.firstOrNull { it.name == name }
    }

    val page = when {
        smsImportOpen -> Page(PageKind.SMS_IMPORT)
        manualType != null -> Page(PageKind.ADD_MANUAL)
        detailMonth != null && detailCategory != null ->
            Page(PageKind.CATEGORY, month = detailMonth, category = detailCategory)

        detailMonth != null -> Page(PageKind.MONTH, month = detailMonth)
        selected == 0 -> Page(PageKind.HOME)
        else -> Page(PageKind.HISTORY)
    }

    // Resolve by id so the inspector always shows the latest AI telemetry from Room.
    val inspectedTransaction = inspectedTransactionId?.let { id ->
        transactions.firstOrNull { it.id == id }
    }
    // Keep the last value while the closing animation runs, after the id is cleared.
    var retainedTransaction by remember { mutableStateOf<UpiTransaction?>(null) }
    LaunchedEffect(inspectedTransaction) {
        if (inspectedTransaction != null) retainedTransaction = inspectedTransaction
    }

    val openInspector: (UpiTransaction) -> Unit = { inspectedTransactionId = it.id }
    val slideDistancePx = with(LocalDensity.current) { 24.dp.roundToPx() }

    // Back only exits the app from Home. Every other page pops one level first.
    BackHandler(
        enabled = inspectedTransaction == null && page.kind != PageKind.HOME
    ) {
        when {
            smsImportOpen -> smsImportOpen = false
            manualEntryType != null -> manualEntryType = null
            categoryDetail != null -> categoryDetail = null
            monthDetail != null -> {
                monthDetail = null
                categoryDetail = null
            }

            selected != 0 -> selected = 0
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                AnimatedVisibility(
                    visible = page.kind == PageKind.HOME || page.kind == PageKind.HISTORY,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    UpiBottomBar(
                        selected = selected,
                        onSelect = { selected = it },
                        onAddClick = { addSheetOpen = true },
                        addSheetOpen = addSheetOpen
                    )
                }
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val direction = if (targetState.isForwardFrom(initialState)) 1 else -1
                    // Forward: the new page enters from the right and the old one exits
                    // left. Back reverses it, so the previous page returns from the left.
                    (slideInHorizontally(tween(200)) { slideDistancePx * direction } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(200)) { -slideDistancePx * direction } + fadeOut(tween(200)))
                },
                label = "page",
                modifier = Modifier.fillMaxSize()
            ) { target ->
                when (target.kind) {
                    PageKind.SMS_IMPORT -> SmsImportScreen(
                        onBack = { smsImportOpen = false },
                        onPick = { transaction ->
                            smsImportOpen = false
                            vm.importTransaction(transaction) { id ->
                                inspectedTransactionId = id
                            }
                        },
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.ADD_MANUAL -> AddManualTransactionScreen(
                        type = manualType ?: TransactionDirection.DEBIT,
                        onBack = { manualEntryType = null },
                        onSave = { transaction ->
                            vm.addTransaction(transaction)
                            manualEntryType = null
                        },
                        customCategories = customCategories,
                        onCreateCustomCategory = vm::createCustomCategory,
                        onDeleteCustomCategory = vm::deleteCustomCategory,
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.CATEGORY -> CategoryDetailScreen(
                        month = target.month ?: YearMonth.now(),
                        category = target.category ?: TransactionCategory.MISCELLANEOUS,
                        transactions = transactions,
                        onBack = { categoryDetail = null },
                        onTransactionClick = openInspector,
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.MONTH -> AiSpendSummaryScreen(
                        month = target.month ?: YearMonth.now(),
                        transactions = transactions,
                        onBack = {
                            monthDetail = null
                            categoryDetail = null
                        },
                        onCategoryClick = { categoryDetail = it.name },
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.HOME -> HomeScreen(
                        transactions = transactions,
                        onViewAll = { selected = 1 },
                        onOpenSpendSummary = { monthDetail = YearMonth.now().toString() },
                        onTransactionClick = openInspector,
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.HISTORY -> HistoryScreen(
                        modifier = Modifier.padding(innerPadding),
                        vm = vm,
                        innerPadding = innerPadding,
                        onMonthClick = { monthDetail = it.toString() },
                        onTransactionClick = openInspector
                    )
                }
            }
        }

        // Transaction details: a full screen that slides up from the bottom and back down.
        AnimatedVisibility(
            visible = inspectedTransaction != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            (inspectedTransaction ?: retainedTransaction)?.let { transaction ->
                TransactionInspectorScreen(
                    transaction = transaction,
                    onBack = { inspectedTransactionId = null },
                    onRerunAi = { vm.rerunAi(it) },
                    onSave = { amount, merchantName, category, remember ->
                        vm.saveManualCategorization(
                            transaction.copy(amount = amount, isEdited = true),
                            merchantName,
                            category,
                            remember
                        )
                        inspectedTransactionId = null
                    },
                    onDelete = { deleted ->
                        inspectedTransactionId = null
                        vm.softDeleteTransaction(deleted.id)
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    if (addSheetOpen) {
        AddTransactionOptionSheet(
            onDismiss = { addSheetOpen = false },
            onSelect = { type ->
                addSheetOpen = false
                manualEntryType = type.name
            },
            onImportSms = {
                addSheetOpen = false
                smsImportOpen = true
            }
        )
    }
}
