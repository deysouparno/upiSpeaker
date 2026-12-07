package com.example.upispeaker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.ui.theme.UpiSpeakerTheme
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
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
    var selected by remember { mutableIntStateOf(0) }
    var monthDetail by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryDetail by rememberSaveable { mutableStateOf<String?>(null) }
    var addSheetOpen by remember { mutableStateOf(false) }
    var manualEntryType by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectedTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val vm: TransactionViewModel = viewModel()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.processPendingTransactions() }
    val detailMonth = monthDetail?.let { YearMonth.parse(it) }
    val detailCategory = categoryDetail?.let { name ->
        TransactionCategory.entries.firstOrNull { it.name == name }
    }
    val manualType = manualEntryType?.let { name ->
        TransactionDirection.entries.firstOrNull { it.name == name }
    }
    // Resolve by id so the inspector always shows the latest AI telemetry from Room.
    val inspectedTransaction = inspectedTransactionId?.let { id ->
        transactions.firstOrNull { it.id == id }
    }
    val openInspector: (UpiTransaction) -> Unit = { inspectedTransactionId = it.id }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = detailMonth == null && manualType == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                UpiBottomBar(
                    selected = selected,
                    onSelect = { selected = it },
                    onAddClick = { addSheetOpen = true }
                )
            }
        }
    ) { innerPadding ->
        when {
            manualType != null -> AddManualTransactionScreen(
                type = manualType,
                onBack = { manualEntryType = null },
                onSave = { transaction ->
                    vm.addTransaction(transaction)
                    manualEntryType = null
                },
                modifier = Modifier.padding(innerPadding)
            )
            detailMonth != null && detailCategory != null -> CategoryDetailScreen(
                month = detailMonth,
                category = detailCategory,
                transactions = transactions,
                onBack = { categoryDetail = null },
                onTransactionClick = openInspector,
                modifier = Modifier.padding(innerPadding)
            )
            detailMonth != null -> AiSpendSummaryScreen(
                month = detailMonth,
                transactions = transactions,
                onBack = {
                    monthDetail = null
                    categoryDetail = null
                },
                onCategoryClick = { categoryDetail = it.name },
                modifier = Modifier.padding(innerPadding)
            )
            selected == 0 -> HomeScreen(
                transactions = transactions,
                onViewAll = { selected = 1 },
                onOpenSpendSummary = { monthDetail = YearMonth.now().toString() },
                onTransactionClick = openInspector,
                modifier = Modifier.padding(innerPadding)
            )
            else -> HistoryScreen(
                modifier = Modifier.padding(innerPadding),
                vm = vm,
                innerPadding = innerPadding,
                onMonthClick = { monthDetail = it.toString() },
                onTransactionClick = openInspector
            )
        }
    }

    if (addSheetOpen) {
        AddTransactionOptionSheet(
            onDismiss = { addSheetOpen = false },
            onSelect = { type ->
                addSheetOpen = false
                manualEntryType = type.name
            }
        )
    }

    inspectedTransaction?.let { transaction ->
        TransactionInspectorDialog(
            transaction = transaction,
            onDismiss = { inspectedTransactionId = null },
            onRerunAi = { vm.rerunAi(it) },
            onCategoryChange = { tx, category -> vm.updateCategory(tx, category) }
        )
    }
}