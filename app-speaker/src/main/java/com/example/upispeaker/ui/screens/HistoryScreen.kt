package com.example.upispeaker.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.upispeaker.BuildConfig
import com.example.upispeaker.TransactionViewModel
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDao
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.database.yearMonth
import com.example.upispeaker.core.txinterceptor.service.isNotificationListenerEnabled
import com.example.upispeaker.core.ui.components.SegmentedFilter
import com.example.upispeaker.core.ui.components.PaymentTransactionItem
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import com.example.upispeaker.SpeakerServices
import com.example.upispeaker.spokenAppName
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.random.Random

private val TEST_APPS = listOf(
    "Paytm", "PhonePe", "Google Pay", "Amazon Pay", "CRED", "BharatPe", "BHIM UPI", "Navi"
)

// Debits are captured from bank SMS, so test debits use bank sender IDs, not UPI apps.
private val TEST_BANKS = listOf("HDFCBK", "SBIUPI", "ICICIT", "AXISBK", "KOTAKB")

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    RECEIVED("Received"),
    SPENT("Spent")
}

@Composable
fun HistoryScreen(
    modifier: Modifier = Modifier,
    vm: TransactionViewModel = viewModel(),
    onTransactionClick: (UpiTransaction) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { AppDatabase.getDatabase(context).transactionDao() }
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    var hasPermission by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hasPermission = isNotificationListenerEnabled(context)
        }
    }

    val filteredTransactions = remember(transactions, filter) {
        when (filter) {
            HistoryFilter.ALL -> transactions
            HistoryFilter.RECEIVED -> transactions.filter {
                it.direction == TransactionDirection.CREDIT.name
            }

            HistoryFilter.SPENT -> transactions.filter {
                it.direction == TransactionDirection.DEBIT.name
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HistoryHeader(            // Clear/Test are developer tools: never ship them in release builds.
            showTestActions = BuildConfig.DEBUG,
            onTest = {
                val direction = TransactionDirection.entries.random()
                val source = if (direction == TransactionDirection.CREDIT) {
                    TEST_APPS.random()
                } else {
                    TEST_BANKS.random()
                }
                val amount = (1..5000).random()
                scope.launch {
                    insertRandomTestTransaction(dao, source, amount, direction)
                    // isTest bypasses quiet hours; chime, boost and TTS come from the shared announcer.
                    SpeakerServices.announcer.announce(
                        "Rupees $amount received on ${spokenAppName(source)}",
                        isTest = true
                    )
                }
            },
            onClear = { scope.launch { dao.clearAll() } }
        )
        SegmentedFilter(
            options = HistoryFilter.entries.map { it.label },
            selectedIndex = filter.ordinal,
            onSelect = { filter = HistoryFilter.entries[it] },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        )
        if (!hasPermission) {
            NotificationAccessCard(
                onGrant = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            )
        }
        TransactionList(
            transactions = filteredTransactions,
            onTransactionClick = onTransactionClick,
            onDelete = { transaction ->
                vm.softDeleteTransaction(transaction.id)
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "Payment removed",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        vm.restoreTransaction(transaction.id)
                    }
                }
            }
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

@Composable
private fun HistoryHeader(
    showTestActions: Boolean,
    onTest: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Transactions",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.weight(1f))
        if (showTestActions) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HistoryActionPill(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Test",
                    onClick = onTest
                )
                HistoryActionPill(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Clear",
                    onClick = onClear
                )
            }
        }
    }
}

/** Compact secondary pill for the debug-only Test/Clear actions in the header. */
@Composable
private fun HistoryActionPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun NotificationAccessCard(onGrant: () -> Unit) {
    val extended = LocalExtendedColors.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Notification access required", fontWeight = FontWeight.Bold)
            Text(
                "Grant notification listener permission to detect UPI payments.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onGrant) {
                Text("Grant Permission")
            }
        }
    }
}

@Composable
private fun ColumnScope.TransactionList(
    transactions: List<UpiTransaction>,
    onTransactionClick: (UpiTransaction) -> Unit,
    onDelete: (UpiTransaction) -> Unit
) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 24.dp
        )
    ) {
        if (transactions.isEmpty()) {
            item { EmptyHistory() }
        } else {
            transactions.groupBy { it.yearMonth() }.forEach { (month, monthTransactions) ->
                item(key = "month-$month") {
                    MonthHeader(
                        month = month,
                        received = monthTransactions
                            .filter { it.direction == TransactionDirection.CREDIT.name }
                            .sumOf { it.amount.toDoubleOrNull() ?: 0.0 },
                        spent = monthTransactions
                            .filter { it.direction == TransactionDirection.DEBIT.name }
                            .sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
                    )
                }
                itemsIndexed(monthTransactions, key = { _, tx -> tx.id }) { index, transaction ->
                    SwipeableLedgerRow(
                        transaction = transaction,
                        shape = ledgerRowShape(index, monthTransactions.size),
                        showDivider = index < monthTransactions.lastIndex,
                        onClick = { onTransactionClick(transaction) },
                        onDelete = { onDelete(transaction) }
                    )
                }
                item(key = "month-gap-$month") { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

/** Rounds only the outer corners so the month still reads as one ledger card. */
private fun ledgerRowShape(index: Int, count: Int): Shape = when {
    count == 1 -> RoundedCornerShape(16.dp)
    index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    index == count - 1 -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
    else -> RectangleShape
}

/**
 * One ledger row that can be swiped left to delete it. The dismiss state snaps back
 * immediately: the row actually disappears through the Room flow, which keeps Undo able
 * to restore it without a stale dismissed state.
 */
@Composable
private fun SwipeableLedgerRow(
    transaction: UpiTransaction,
    shape: Shape,
    showDivider: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val extended = LocalExtendedColors.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
            false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(extended.debitContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete payment",
                    tint = extended.debitText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) {
        Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column {
                PaymentTransactionItem(transaction = transaction, onClick = onClick)
                if (showDivider) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(start = 68.dp)
                    )
                }
            }
        }
    }
}

/** Flat month header: name on the left, static received/spent totals on the right. */
@Composable
private fun MonthHeader(month: YearMonth, received: Double, spent: Double) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.weight(1f))
        MonthTotals(received = received, spent = spent)
    }
}

/**
 * Non-clickable inline totals. Zero values are omitted, so the [HistoryFilter] tab that is
 * active naturally decides what appears: All shows both sides, Received only credits and
 * Spent only debits.
 */
@Composable
private fun MonthTotals(received: Double, spent: Double) {
    val extended = LocalExtendedColors.current
    val style = MaterialTheme.typography.labelMedium
        .copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)
        .tabularFigures()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (received > 0.0) {
            Text(
                text = "+ ${formatCurrencyCompact(received)}",
                style = style,
                color = extended.creditText
            )
        }
        if (received > 0.0 && spent > 0.0) {
            Text(
                text = "·",
                style = style,
                color = extended.textMuted
            )
        }
        if (spent > 0.0) {
            Text(
                text = "- ${formatCurrencyCompact(spent)}",
                style = style,
                color = extended.debitText
            )
        }
    }
}

@Composable
private fun EmptyHistory() {
    val extended = LocalExtendedColors.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Rounded.Inbox,
            contentDescription = null,
            tint = extended.textMuted,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text("No transactions yet", style = MaterialTheme.typography.titleMedium)
        Text(
            "UPI payments will appear here",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private suspend fun insertRandomTestTransaction(
    dao: TransactionDao,
    appName: String,
    amount: Int,
    direction: TransactionDirection
) {
    val fiveYearsMs = 5L * 365 * 24 * 60 * 60 * 1000
    // Inclusive range: from five years ago up to the present moment.
    val randomTimestamp = System.currentTimeMillis() - Random.nextLong(fiveYearsMs + 1)
    val message = "Test notification $appName $amount $randomTimestamp"
    if (dao.countByMessage(message) == 0) {
        dao.insert(
            UpiTransaction(
                appName = appName,
                amount = amount.toString(),
                rawInterceptedText = message,
                direction = direction.name,
                category = if (direction == TransactionDirection.DEBIT) {
                    TransactionCategory.entries.random().name
                } else {
                    TransactionCategory.MONEY_TRANSFER.name
                },
                categorizationStatus = CategorizationStatus.AI_DONE.name,
                aiEngineUsed = UpiTransaction.AI_ENGINE_SPEAKER,
                timestamp = randomTimestamp
            )
        )
    }
}
