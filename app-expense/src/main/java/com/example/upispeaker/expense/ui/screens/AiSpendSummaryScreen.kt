package com.example.upispeaker.expense.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.database.yearMonth
import com.example.upispeaker.core.ui.amountValue
import com.example.upispeaker.core.ui.categoryEnum
import com.example.upispeaker.core.ui.categoryIcon
import com.example.upispeaker.core.ui.formatCurrency
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.CardOverlineStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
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
    val extended = LocalExtendedColors.current
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extended.aiInsightContainer,
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = extended.aiInsightAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = "AI Spend Summary",
                    style = MaterialTheme.typography.titleLarge
                )
            }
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryColumn(
                label = "Total Received",
                amount = received,
                countLabel = paymentCountLabel(creditCount, "received"),
                color = extended.creditText,
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(58.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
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
            style = CardOverlineStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = formatCurrency(amount),
            style = MaterialTheme.typography.titleLarge.tabularFigures(),
            fontWeight = FontWeight.SemiBold,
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
    val iconTint = when (item.category) {
        TransactionCategory.BILL_PAYMENTS,
        TransactionCategory.MONEY_TRANSFER -> extended.debitText

        else -> MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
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
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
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
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.Rounded.PieChart,
                contentDescription = null,
                tint = extended.textMuted,
                modifier = Modifier.size(30.dp)
            )
            Text(
                "No spending this month",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Debit payments will be grouped by category here",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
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
