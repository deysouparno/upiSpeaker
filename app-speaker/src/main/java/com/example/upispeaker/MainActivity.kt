package com.example.upispeaker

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.ui.components.UpiBottomBar
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
import com.example.upispeaker.feature.qr.QrViewModel
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import com.example.upispeaker.feature.qr.ui.QrEditorSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.upispeaker.core.ui.screens.AddManualTransactionScreen
import com.example.upispeaker.core.ui.screens.AddTransactionOptionSheet
import com.example.upispeaker.ui.screens.HistoryScreen
import com.example.upispeaker.ui.screens.HomeScreen
import com.example.upispeaker.ui.screens.SmsImportScreen
import com.example.upispeaker.ui.screens.TransactionDetailSheet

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

private enum class PageKind { HOME, HISTORY, ADD_MANUAL, SMS_IMPORT }

@Composable
fun MainApp() {
    val vm: TransactionViewModel = viewModel()
    val qrVm: QrViewModel = viewModel()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val customCategories by vm.customCategories.collectAsStateWithLifecycle()
    val qrProfiles by qrVm.profiles.collectAsStateWithLifecycle()

    var selected by rememberSaveable { mutableIntStateOf(0) }
    var addSheetOpen by remember { mutableStateOf(false) }
    var manualEntryType by rememberSaveable { mutableStateOf<String?>(null) }
    var smsImportOpen by rememberSaveable { mutableStateOf(false) }
    var qrEditorOpen by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<QrProfileEntity?>(null) }
    var editingTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var detailTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val manualType = manualEntryType?.let { name ->
        TransactionDirection.entries.firstOrNull { it.name == name }
    }
    val editingTransaction = editingTransactionId?.let { id ->
        transactions.firstOrNull { it.id == id }
    }

    val page = when {
        smsImportOpen -> PageKind.SMS_IMPORT
        manualType != null || editingTransaction != null -> PageKind.ADD_MANUAL
        selected == 0 -> PageKind.HOME
        else -> PageKind.HISTORY
    }

    BackHandler(enabled = page != PageKind.HOME) {
        when {
            smsImportOpen -> smsImportOpen = false
            editingTransactionId != null -> editingTransactionId = null
            manualEntryType != null -> manualEntryType = null
            selected != 0 -> selected = 0
        }
    }

    val openQrEditor: (QrProfileEntity?) -> Unit = { profile ->
        editingProfile = profile
        qrEditorOpen = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                AnimatedVisibility(
                    visible = page == PageKind.HOME || page == PageKind.HISTORY,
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
            val slideDistancePx = with(LocalDensity.current) { 24.dp.roundToPx() }
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    // Forward: the new page enters from the right and the old one exits
                    // left. Back reverses it, so the previous page returns from the left.
                    (slideInHorizontally(tween(200)) { slideDistancePx * direction } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(200)) { -slideDistancePx * direction } + fadeOut(tween(200)))
                },
                label = "page",
                modifier = Modifier.fillMaxSize()
            ) { target ->
                when (target) {
                    PageKind.HOME -> HomeScreen(
                        transactions = transactions,
                        qrProfiles = qrProfiles,
                        onAddQr = { openQrEditor(null) },
                        onEditQr = { openQrEditor(it) },
                        onViewAll = { selected = 1 },
                        onTransactionClick = { detailTransactionId = it.id },
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.HISTORY -> HistoryScreen(
                        modifier = Modifier.padding(innerPadding),
                        vm = vm,
                        onTransactionClick = { detailTransactionId = it.id }
                    )

                    PageKind.ADD_MANUAL -> AddManualTransactionScreen(
                        type = manualType
                            ?: editingTransaction?.direction?.let { name ->
                                TransactionDirection.entries.firstOrNull { it.name == name }
                            }
                            ?: TransactionDirection.DEBIT,
                        onBack = {
                            manualEntryType = null
                            editingTransactionId = null
                        },
                        onSave = { transaction ->
                            if (editingTransactionId != null) {
                                vm.updateTransaction(transaction)
                            } else {
                                vm.addTransaction(transaction)
                            }
                            manualEntryType = null
                            editingTransactionId = null
                        },
                        editingTransaction = editingTransaction,
                        customCategories = customCategories,
                        onCreateCustomCategory = vm::createCustomCategory,
                        onDeleteCustomCategory = vm::deleteCustomCategory,
                        modifier = Modifier.padding(innerPadding)
                    )

                    PageKind.SMS_IMPORT -> SmsImportScreen(
                        onBack = { smsImportOpen = false },
                        onPick = { transaction ->
                            smsImportOpen = false
                            vm.importTransaction(transaction) {}
                        },
                        existingTransactions = transactions,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 16.dp)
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

    val detailTransaction = detailTransactionId?.let { id ->
        transactions.firstOrNull { it.id == id }
    }
    if (detailTransaction != null) {
        TransactionDetailSheet(
            transaction = detailTransaction,
            onDismiss = { detailTransactionId = null },
            onEdit = { transaction ->
                detailTransactionId = null
                editingTransactionId = transaction.id
            },
            onDelete = { transaction ->
                detailTransactionId = null
                vm.softDeleteTransaction(transaction.id)
                scope.launch {
                    // Exactly five seconds to undo, then the snackbar goes away.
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
                        vm.restoreTransaction(transaction.id)
                    }
                }
            },
            onSplit = { transaction ->
                detailTransactionId = null
                vm.splitMergedTransaction(transaction)
            }
        )
    }
}
