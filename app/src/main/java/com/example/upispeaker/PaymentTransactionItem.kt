package com.example.upispeaker

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.UpiSpeakerTheme
import java.text.NumberFormat
import java.util.Locale

@Composable
fun PaymentTransactionItem(
    transaction: UpiTransaction,
    onReplay: () -> Unit
) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(40.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .padding(6.dp)
            ) {
                val iconRes = when (transaction.appName.lowercase()) {
                    "paytm" -> R.drawable.ic_paytm
                    "phonepe" -> R.drawable.ic_phonepe
                    "google pay" -> R.drawable.ic_google_pay
                    "amazon pay" -> R.drawable.ic_amazon_pay
                    else -> R.drawable.ic_upi
                }
                Icon(
                    painter = androidx.compose.ui.res.painterResource(id = iconRes),
                    contentDescription = transaction.appName,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.appName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${transaction.appName} • ${java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(java.util.Date(transaction.timestamp))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = extended.creditContainer
            ) {
                Text(
                    text = "+ ₹${transaction.amount}",
                    color = extended.creditText,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PaymentTransactionItemPreview() {
    UpiSpeakerTheme {
        PaymentTransactionItem(
            transaction = UpiTransaction(
                id = 1,
                appName = "Google Pay",
                amount = "1250.00",
                rawMessage = "test",
                timestamp = System.currentTimeMillis()
            ),
            onReplay = {}
        )
    }
}