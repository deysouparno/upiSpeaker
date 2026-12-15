package com.example.upispeaker.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.upispeaker.BuildConfig
import com.example.upispeaker.TransactionViewModel
import com.example.upispeaker.data.CategorizationStatus
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDao
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.data.yearMonth
import com.example.upispeaker.service.UpiNotificationService
import com.example.upispeaker.ui.components.TransactionLedgerCard
import com.example.upispeaker.ui.formatCurrencyCompact
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.tabularFigures
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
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
    innerPadding: PaddingValues = PaddingValues(0.dp),
    onMonthClick: (YearMonth) -> Unit = {},
    onTransactionClick: (UpiTransaction) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val isCategorizing by vm.isCategorizing.collectAsStateWithLifecycle()
    var hasPermission by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }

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

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            HistoryHeader(isCategorizing = isCategorizing)
            FilterBar(selected = filter, onSelect = { filter = it })
            if (!hasPermission) {
                NotificationAccessCard(
                    onGrant = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
            }
            TransactionList(
                transactions = filteredTransactions,
                bottomPadding = innerPadding.calculateBottomPadding(),
                onMonthClick = onMonthClick,
                onTransactionClick = onTransactionClick
            )
        }
        // Clear/Test are developer tools: never ship them in release builds.
        if (BuildConfig.DEBUG) {
            HistoryActions(bottomPadding = innerPadding.calculateBottomPadding())
        }
    }
}

@Composable
private fun HistoryHeader(isCategorizing: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Transactions",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.weight(1f))
        if (isCategorizing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    "AI categorizing…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FilterBar(selected: HistoryFilter, onSelect: (HistoryFilter) -> Unit) {
    val options = HistoryFilter.entries
    val selectedIndex = options.indexOf(selected)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(36.dp)) {
            val tabWidth = maxWidth / options.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex.toFloat(),
                animationSpec = spring(stiffness = 480f, dampingRatio = 0.85f),
                label = "filterPill"
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEach { filter ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(filter) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (filter == selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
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
    bottomPadding: Dp,
    onMonthClick: (YearMonth) -> Unit,
    onTransactionClick: (UpiTransaction) -> Unit
) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding + 120.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (transactions.isEmpty()) {
            item { EmptyHistory() }
        } else {
            transactions.groupBy { it.yearMonth() }.forEach { (month, monthTransactions) ->
                item(key = "month-$month") {
                    MonthHeader(
                        month = month,
                        spent = monthTransactions
                            .filter { it.direction == TransactionDirection.DEBIT.name }
                            .sumOf { it.amount.toDoubleOrNull() ?: 0.0 },
                        onClick = { onMonthClick(month) }
                    )
                }
                item(key = "month-card-$month") {
                    TransactionLedgerCard(
                        transactions = monthTransactions,
                        onClick = onTransactionClick
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth, spent: Double, onClick: () -> Unit) {
    val extended = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.weight(1f))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (spent > 0) "AI Spend •" else "Summary",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (spent > 0) {
                    Text(
                        text = formatCurrencyCompact(spent),
                        style = MaterialTheme.typography.labelSmall.tabularFigures(),
                        fontWeight = FontWeight.SemiBold,
                        color = extended.debitText
                    )
                }
                Text(
                    text = "›",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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

@Composable
private fun BoxScope.HistoryActions(bottomPadding: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { AppDatabase.getDatabase(context).transactionDao() }

    Column(
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TestActionButton(
            icon = Icons.Rounded.Delete,
            label = "Clear",
            onClick = { scope.launch { dao.clearAll() } }
        )
        TestActionButton(
            icon = Icons.Rounded.PlayArrow,
            label = "Test",
            onClick = {
                val direction = TransactionDirection.entries.random()
                val source = if (direction == TransactionDirection.CREDIT) {
                    TEST_APPS.random()
                } else {
                    TEST_BANKS.random()
                }
                val amount = (1..5000).random()
                speakTestAnnouncement(context, source, amount)
                scope.launch { insertRandomTestTransaction(dao, source, amount, direction) }
            }
        )
    }
}

@Composable
private fun TestActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.height(38.dp).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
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
                categorizationStatus = if (direction == TransactionDirection.DEBIT) {
                    CategorizationStatus.PENDING_AI.name
                } else {
                    CategorizationStatus.AI_DONE.name
                },
                timestamp = randomTimestamp
            )
        )
    }
}

private fun speakTestAnnouncement(context: Context, appName: String, amount: Int) {
    val speakName = if (appName.equals("Paytm", ignoreCase = true)) "Pay T M" else appName
    lateinit var ttsRef: TextToSpeech
    ttsRef = TextToSpeech(context) { status ->
        if (status == TextToSpeech.SUCCESS) {
            ttsRef.language = Locale("en", "IN")
            ttsRef.speak(
                "Rupees $amount received on $speakName",
                TextToSpeech.QUEUE_FLUSH,
                null,
                null
            )
        }
    }
}

fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    )
    val componentName = ComponentName(context, UpiNotificationService::class.java)
    return flat?.contains(componentName.flattenToString()) == true
}
