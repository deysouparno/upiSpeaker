package com.example.upispeaker.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.core.ui.R
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.ui.amountValue
import com.example.upispeaker.core.ui.categoryEnum
import com.example.upispeaker.core.ui.categoryIcon
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.AmountPillStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
import com.example.upispeaker.core.ui.theme.tabularFigures
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A month (or the recent-payments list) rendered as one continuous ledger card.
 * Rows are separated by a hairline inset to the start of the transaction title, while
 * each row keeps its own click target.
 */
@Composable
fun TransactionLedgerCard(
    transactions: List<UpiTransaction>,
    onClick: (UpiTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            transactions.forEachIndexed { index, transaction ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(start = 68.dp)
                    )
                }
                PaymentTransactionItem(
                    transaction = transaction,
                    onClick = { onClick(transaction) },
                    onLongClick = { onClick(transaction) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PaymentTransactionItem(
    transaction: UpiTransaction,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val extended = LocalExtendedColors.current
    val isDebit = transaction.direction == TransactionDirection.DEBIT.name
    val category = transaction.categoryEnum()
    val clickModifier = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            onClick = { onClick?.invoke() },
            onLongClick = { onLongClick?.invoke() }
        )
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickModifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isDebit) {
            CategoryBadge(category = category)
        } else {
            UpiAppBadge(appName = transaction.appName)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title(transaction, isDebit),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            SubtitleRow(transaction = transaction, isDebit = isDebit, category = category)
        }
        AmountPill(amount = transaction.amountValue(), isDebit = isDebit)
    }
}

private fun title(transaction: UpiTransaction, isDebit: Boolean): String {
    if (isDebit) return transaction.merchantName ?: transaction.appName
    // Credits lead with the person/number who sent the money, falling back to the app.
    return transaction.senderName?.takeIf { it.isNotBlank() }
        ?: transaction.appName
}

@Composable
private fun SubtitleRow(
    transaction: UpiTransaction,
    isDebit: Boolean,
    category: TransactionCategory
) {
    val date = Date(transaction.timestamp)
    val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(date)
    val text = if (isDebit) {
        val day = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(date)
        // Custom categories never enter the fixed enum; they are displayed separately.
        val categoryLabel = transaction.customCategoryName ?: category.displayName
        "$categoryLabel • $day, $time"
    } else {
        "Received via ${transaction.appName} • $time"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        when {
            transaction.categorizationStatus == CategorizationStatus.PENDING_AI.name -> AnalyzingBadge()
            transaction.isManual -> ManualBadge(transaction = transaction)
        }
    }
}

@Composable
private fun AnalyzingBadge() {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = extended.aiInsightContainer
    ) {
        Text(
            text = "Analyzing…",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = extended.aiInsightAccent,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun ManualBadge(transaction: UpiTransaction) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = if (transaction.appName == "Cash") "Offline" else "Manual",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun UpiAppBadge(appName: String) {
    val extended = LocalExtendedColors.current
    val brandIcon = brandIconFor(appName)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                appName.equals("Cash", ignoreCase = true) -> Icon(
                    imageVector = Icons.Rounded.Payments,
                    contentDescription = appName,
                    tint = extended.creditText,
                    modifier = Modifier.size(22.dp)
                )

                brandIcon != null -> Icon(
                    painter = painterResource(id = brandIcon),
                    contentDescription = appName,
                    modifier = Modifier.size(24.dp)
                )

                else -> Icon(
                    imageVector = Icons.Rounded.AccountBalance,
                    contentDescription = appName,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun CategoryBadge(category: TransactionCategory) {
    val extended = LocalExtendedColors.current
    val tint = when (category) {
        TransactionCategory.BILL_PAYMENTS,
        TransactionCategory.MONEY_TRANSFER -> extended.debitText

        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = category.displayName,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun AmountPill(amount: Double, isDebit: Boolean) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isDebit) extended.debitContainer else extended.creditContainer
    ) {
        Text(
            text = "${if (isDebit) "-" else "+"} ${formatCurrencyCompact(amount)}",
            color = if (isDebit) extended.debitText else extended.creditText,
            style = AmountPillStyle.tabularFigures(),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun brandIconFor(appName: String): Int? = when (appName.lowercase()) {
    "paytm" -> R.drawable.ic_paytm
    "phonepe" -> R.drawable.ic_phonepe
    "google pay" -> R.drawable.ic_google_pay
    "amazon pay" -> R.drawable.ic_amazon_pay
    "upi", "other upi", "bhim" -> R.drawable.ic_upi
    else -> null
}

@Preview(showBackground = true)
@Composable
fun PaymentTransactionItemPreview() {
    UpiSpeakerTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TransactionLedgerCard(
                transactions = listOf(
                    UpiTransaction(
                        id = 1,
                        appName = "Google Pay",
                        amount = "1250.00",
                        rawInterceptedText = "test",
                        senderName = "Rahul Sharma",
                        timestamp = System.currentTimeMillis()
                    ),
                    UpiTransaction(
                        id = 2,
                        appName = "HDFCBK",
                        amount = "2949.00",
                        rawInterceptedText = "test",
                        direction = TransactionDirection.DEBIT.name,
                        merchantName = "Amazon",
                        category = TransactionCategory.SHOPPING.name,
                        timestamp = System.currentTimeMillis()
                    ),
                    UpiTransaction(
                        id = 3,
                        appName = "Cash",
                        amount = "600.00",
                        rawInterceptedText = "Manual entry",
                        isManual = true,
                        timestamp = System.currentTimeMillis()
                    )
                ),
                onClick = {}
            )
        }
    }
}
