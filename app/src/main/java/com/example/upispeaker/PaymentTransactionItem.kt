package com.example.upispeaker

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
import androidx.compose.material.icons.outlined.Payments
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
import com.example.upispeaker.data.AiStatus
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.ui.amountValue
import com.example.upispeaker.ui.categoryEnum
import com.example.upispeaker.ui.formatCurrencyCompact
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.UpiSpeakerTheme
import com.example.upispeaker.ui.theme.tabularFigures
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = { onClick?.invoke() },
                        onLongClick = { onLongClick?.invoke() }
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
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
        "${category.displayName} • $day, $time"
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
            transaction.aiStatus == AiStatus.PENDING.name -> AnalyzingBadge()
            transaction.isManual -> ManualBadge(transaction = transaction)
        }
    }
}

@Composable
private fun AnalyzingBadge() {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = extended.aiAccent.copy(alpha = 0.14f)
    ) {
        Text(
            text = "Analyzing…",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = extended.aiAccent,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun ManualBadge(transaction: UpiTransaction) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extended.cardBorder)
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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extended.cardBorderStrong),
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (appName == "Cash") {
                Icon(
                    imageVector = Icons.Outlined.Payments,
                    contentDescription = appName,
                    tint = extended.creditText,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    painter = painterResource(id = iconFor(appName)),
                    contentDescription = appName,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun CategoryBadge(category: TransactionCategory) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extended.cardBorderStrong),
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = category.displayName,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun AmountPill(amount: Double, isDebit: Boolean) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isDebit) extended.debitContainer else extended.creditContainer
    ) {
        Text(
            text = "${if (isDebit) "-" else "+"} ${formatCurrencyCompact(amount)}",
            color = if (isDebit) extended.debitText else extended.creditText,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium.tabularFigures(),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun iconFor(appName: String): Int = when (appName.lowercase()) {
    "paytm" -> R.drawable.ic_paytm
    "phonepe" -> R.drawable.ic_phonepe
    "google pay" -> R.drawable.ic_google_pay
    "amazon pay" -> R.drawable.ic_amazon_pay
    else -> R.drawable.ic_upi
}

@Preview(showBackground = true)
@Composable
fun PaymentTransactionItemPreview() {
    UpiSpeakerTheme {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentTransactionItem(
                transaction = UpiTransaction(
                    id = 1,
                    appName = "Google Pay",
                    amount = "1250.00",
                    rawInterceptedText = "test",
                    senderName = "Rahul Sharma",
                    timestamp = System.currentTimeMillis()
                )
            )
            PaymentTransactionItem(
                transaction = UpiTransaction(
                    id = 2,
                    appName = "HDFCBK",
                    amount = "2949.00",
                    rawInterceptedText = "test",
                    direction = TransactionDirection.DEBIT.name,
                    merchantName = "Amazon",
                    category = TransactionCategory.SHOPPING.name,
                    timestamp = System.currentTimeMillis()
                )
            )
            PaymentTransactionItem(
                transaction = UpiTransaction(
                    id = 3,
                    appName = "Cash",
                    amount = "600.00",
                    rawInterceptedText = "Manual entry",
                    isManual = true,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }
}
