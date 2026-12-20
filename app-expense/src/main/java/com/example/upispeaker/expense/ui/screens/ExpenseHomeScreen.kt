package com.example.upispeaker.expense.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.database.localDate
import com.example.upispeaker.core.database.yearMonth
import com.example.upispeaker.core.txinterceptor.service.isNotificationListenerEnabled
import com.example.upispeaker.expense.ui.components.BreakdownCard
import com.example.upispeaker.core.ui.components.TransactionLedgerCard
import com.example.upispeaker.core.ui.HeroCurrencyAmount
import com.example.upispeaker.core.ui.amountValue
import com.example.upispeaker.core.ui.categoryEnum
import com.example.upispeaker.core.ui.formatCurrency
import com.example.upispeaker.core.ui.theme.CardOverlineStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(
    transactions: List<UpiTransaction>,
    onViewAll: () -> Unit = {},
    onOpenSpendSummary: () -> Unit = {},
    onTransactionClick: (UpiTransaction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationAccessGranted by remember {
        mutableStateOf(isNotificationListenerEnabled(context))
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notificationAccessGranted = isNotificationListenerEnabled(context)
        }
    }

    val todayTransactions = transactions.filter { it.localDate() == LocalDate.now() }
    val credited = todayTransactions.filter { it.direction == TransactionDirection.CREDIT.name }
    val debited = todayTransactions.filter { it.direction == TransactionDirection.DEBIT.name }

    LazyColumn(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            HomeTopBar(
                notificationAccessGranted = notificationAccessGranted,
                onAccessClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            )
        }
        item { CollectionCard(credited = credited, debited = debited) }
        item { OfflineBanner() }
        item { AiSpendSummaryCard(transactions = transactions, onClick = onOpenSpendSummary) }
        item { BreakdownCard(transactions = transactions) }
        item { RecentPaymentsHeader(onViewAll = onViewAll) }
        if (transactions.isNotEmpty()) {
            item {
                TransactionLedgerCard(
                    transactions = transactions.take(5),
                    onClick = onTransactionClick
                )
            }
        } else {
            item { EmptyPaymentsCard() }
        }
    }
}

@Composable
private fun HomeTopBar(notificationAccessGranted: Boolean, onAccessClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Expense Tracker", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.weight(1f))
        AutoTrackBadge(granted = notificationAccessGranted, onClick = onAccessClick)
    }
}

/**
 * Compact notification-access pill: emerald when the listener is granted, amber when the
 * user still has to allow it. Tapping opens the system notification-access settings.
 */
@Composable
private fun AutoTrackBadge(granted: Boolean, onClick: () -> Unit) {
    val extended = LocalExtendedColors.current
    val darkTheme = isSystemInDarkTheme()

    val dotColor = when {
        granted -> extended.creditText
        darkTheme -> Color(0xFFFBBF24)
        else -> Color(0xFF9A5B00)
    }
    val label = if (granted) "Auto-track" else "Allow Access"
    val description = if (granted) {
        "Auto-tracking active. Tap to manage notification access."
    } else {
        "Auto-tracking off. Tap to allow notification access."
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CollectionCard(credited: List<UpiTransaction>, debited: List<UpiTransaction>) {
    val extended = LocalExtendedColors.current
    val total = credited.sumOf { it.amountValue() }
    val spent = debited.sumOf { it.amountValue() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "TODAY'S COLLECTION",
                style = CardOverlineStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            AnimatedContent(
                targetState = total,
                transitionSpec = {
                    (slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutVertically(tween(220)) { -it / 3 } + fadeOut(tween(220)))
                },
                contentAlignment = Alignment.CenterStart,
                label = "collectionAmount"
            ) { amount ->
                HeroCurrencyAmount(amount = amount)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${credited.size} Payments",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Avg ${formatCurrency(if (credited.isEmpty()) 0.0 else total / credited.size, decimals = 0)}",
                    style = MaterialTheme.typography.bodySmall.tabularFigures(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Spent today • ${debited.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatCurrency(spent),
                    style = MaterialTheme.typography.titleSmall.tabularFigures(),
                    fontWeight = FontWeight.Bold,
                    color = extended.debitText
                )
            }
        }
    }
}

/**
 * Quiet trust strip: the whole pipeline is on-device, which is the argument for granting
 * notification access. Kept to two short lines so it never competes with the hero card.
 */
@Composable
private fun OfflineBanner() {
    val extended = LocalExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Fully offline",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Notifications are read on this phone. Nothing is sent anywhere.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AiSpendSummaryCard(transactions: List<UpiTransaction>, onClick: () -> Unit) {
    val extended = LocalExtendedColors.current
    val month = YearMonth.now()
    val debits = transactions.filter {
        it.yearMonth() == month && it.direction == TransactionDirection.DEBIT.name
    }
    val spent = debits.sumOf { it.amountValue() }
    val topCategory = debits
        .groupBy { it.categoryEnum() }
        .maxByOrNull { entry -> entry.value.sumOf { it.amountValue() } }
        ?.key

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extended.aiInsightContainer,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = extended.aiInsightAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "AI Spend Summary",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.aiInsightAccent
                )
                Text(
                    "This Month Spent",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatCurrency(spent),
                    style = MaterialTheme.typography.titleLarge.tabularFigures(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                topCategory?.let {
                    Text(
                        "Top: ${it.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RecentPaymentsHeader(onViewAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Recent Payments", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = onViewAll) { Text("View All") }
    }
}

@Composable
private fun EmptyPaymentsCard() {
    val extended = LocalExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.Rounded.Inbox,
                contentDescription = null,
                tint = extended.textMuted,
                modifier = Modifier.size(34.dp)
            )
            Text(
                "No payments yet",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Incoming UPI payments will appear here automatically",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
