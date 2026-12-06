package com.example.upispeaker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.data.yearMonth
import com.example.upispeaker.ui.amountValue
import com.example.upispeaker.ui.categoryEnum
import com.example.upispeaker.ui.formatCurrency
import com.example.upispeaker.ui.formatCurrencyCompact
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.tabularFigures
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private data class CategorySpending(
    val category: TransactionCategory,
    val amount: Double,
    val count: Int
)

@Composable
fun AiSpendSummaryScreen(
    month: YearMonth,
    transactions: List<UpiTransaction>,
    onBack: () -> Unit,
    onCategoryClick: (TransactionCategory) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val monthTransactions = remember(transactions, month) {
        transactions.filter { it.yearMonth() == month }
    }
    val debits = remember(monthTransactions) {
        monthTransactions.filter { it.direction == TransactionDirection.DEBIT.name }
    }
    val spent = debits.sumOf { it.amountValue() }
    val received = monthTransactions
        .filter { it.direction == TransactionDirection.CREDIT.name }
        .sumOf { it.amountValue() }
    val categories = remember(debits) {
        debits.groupBy { it.categoryEnum() }
            .map { (category, txs) ->
                CategorySpending(
                    category = category,
                    amount = txs.sumOf { it.amountValue() },
                    count = txs.size
                )
            }
            .filter { it.amount > 0.0 }
            .sortedByDescending { it.amount }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AiSpendTopBar(month = month, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MonthSummaryCard(
                    spent = spent,
                    received = received,
                    debitCount = debits.size,
                    creditCount = monthTransactions.count {
                        it.direction == TransactionDirection.CREDIT.name
                    }
                )
            }
            item {
                Text(
                    "Spending by category",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            if (categories.isEmpty()) {
                item { EmptyMonthSpending() }
            } else {
                items(categories, key = { it.category.name }) { item ->
                    CategorySpendingCard(
                        item = item,
                        totalSpent = spent,
                        onClick = { onCategoryClick(item.category) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AiSpendTopBar(month: YearMonth, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column {
            Text(
                text = "AI Spend Summary",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MonthSummaryCard(
    spent: Double,
    received: Double,
    debitCount: Int,
    creditCount: Int
) {
    val extended = LocalExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, extended.cardBorderStrong)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            SummaryColumn(
                label = "Total Received",
                amount = received,
                countLabel = paymentCountLabel(creditCount, "received"),
                color = extended.creditText,
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.weight(1f)
            )
            SummaryColumn(
                label = "Total Spent",
                amount = spent,
                countLabel = paymentCountLabel(debitCount, "debit"),
                color = extended.debitText,
                horizontalAlignment = Alignment.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryColumn(
    label: String,
    amount: Double,
    countLabel: String,
    color: Color,
    horizontalAlignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = formatCurrency(amount),
            style = MaterialTheme.typography.headlineSmall.tabularFigures(),
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = color
        )
        Text(
            text = countLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CategorySpendingCard(
    item: CategorySpending,
    totalSpent: Double,
    onClick: () -> Unit
) {
    val extended = LocalExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(modifier = Modifier.clickable(onClick = onClick)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = categoryIcon(item.category),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.height(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.category.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        paymentCountLabel(item.count, "debit"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatCurrencyCompact(item.amount),
                        style = MaterialTheme.typography.titleSmall.tabularFigures(),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        percentLabel(item.amount, totalSpent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = {
                    if (totalSpent <= 0.0) 0f else (item.amount / totalSpent).toFloat()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 12.dp)
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}

@Composable
private fun EmptyMonthSpending() {
    val extended = LocalExtendedColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No spending this month")
            Text(
                "Debit payments will be grouped by category here",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun percentLabel(amount: Double, total: Double): String {
    if (total <= 0.0) return "0%"
    val percent = amount / total * 100
    return if (percent < 1) "<1%" else "${percent.roundToInt()}%"
}

private fun paymentCountLabel(count: Int, verb: String): String =
    "$count $verb ${if (count == 1) "payment" else "payments"}"
