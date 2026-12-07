package com.example.upispeaker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.data.localDate
import com.example.upispeaker.data.yearMonth
import com.example.upispeaker.ui.amountValue
import com.example.upispeaker.ui.categoryEnum
import com.example.upispeaker.ui.formatCurrency
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.tabularFigures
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
    val todayTransactions = transactions.filter { it.localDate() == LocalDate.now() }
    val credited = todayTransactions.filter { it.direction == TransactionDirection.CREDIT.name }
    val debited = todayTransactions.filter { it.direction == TransactionDirection.DEBIT.name }

    LazyColumn(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { HomeTopBar() }
        item { CollectionCard(credited = credited, debited = debited) }
        item { AiSpendSummaryCard(transactions = transactions, onClick = onOpenSpendSummary) }
        item { BreakdownCard(transactions = transactions) }
        item { RecentPaymentsHeader(onViewAll = onViewAll) }
        items(transactions.take(5)) { txn ->
            PaymentTransactionItem(
                transaction = txn,
                onClick = { onTransactionClick(txn) },
                onLongClick = { onTransactionClick(txn) }
            )
        }
        if (transactions.isEmpty()) {
            item { EmptyPaymentsCard() }
        }
    }
}

@Composable
private fun HomeTopBar() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("UPI Speaker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CollectionCard(credited: List<UpiTransaction>, debited: List<UpiTransaction>) {
    val extended = LocalExtendedColors.current
    val total = credited.sumOf { it.amountValue() }
    val spent = debited.sumOf { it.amountValue() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, extended.cardBorderStrong)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "TODAY'S COLLECTION",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                formatCurrency(total),
                style = MaterialTheme.typography.headlineLarge.tabularFigures(),
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${credited.size} Payments", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Avg ${formatCurrency(if (credited.isEmpty()) 0.0 else total / credited.size, decimals = 0)}",
                    style = MaterialTheme.typography.bodySmall.tabularFigures()
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 2.dp)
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, extended.cardBorderStrong)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = extended.aiAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "AI Spend Summary",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.aiAccent
                    )
                }
                Text(
                    "This Month Spent",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatCurrency(spent),
                    style = MaterialTheme.typography.titleLarge.tabularFigures(),
                    fontWeight = FontWeight.Bold
                )
                topCategory?.let {
                    Text(
                        "Top: ${it.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "→",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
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
        Text("Recent Payments", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        TextButton(onClick = onViewAll) { Text("View All") }
    }
}

@Composable
private fun EmptyPaymentsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("📭", style = MaterialTheme.typography.displaySmall)
            Text("No payments yet", style = MaterialTheme.typography.titleSmall)
            Text(
                "Incoming UPI payments will appear here automatically",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
