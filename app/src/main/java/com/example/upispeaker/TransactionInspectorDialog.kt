package com.example.upispeaker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.example.upispeaker.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionInspectorDialog(
    transaction: UpiTransaction,
    onDismiss: () -> Unit,
    onRerunAi: (UpiTransaction) -> Unit,
    onCategoryChange: (UpiTransaction, TransactionCategory) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InspectorHeader(transaction)
            InspectorSection(
                title = "1. INTERCEPTED TEXT",
                text = transaction.rawInterceptedText,
                copyable = true
            )
            InspectorSection(
                title = "2. SENT TO AI MODEL",
                text = transaction.aiInputText
                    ?: "Not sent to AI yet (Pending foreground run)"
            )
            InspectorSection(
                title = "3. RECEIVED FROM AI MODEL",
                text = transaction.aiOutputText ?: "Awaiting AI response..."
            )
            Button(
                onClick = { onRerunAi(transaction) },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Re-run AI Now")
            }
            CategoryOverrideChips(
                current = transaction.categoryEnum(),
                onSelect = { category -> onCategoryChange(transaction, category) }
            )
        }
    }
}

@Composable
private fun InspectorHeader(transaction: UpiTransaction) {
    val extended = LocalExtendedColors.current
    val isDebit = transaction.direction == TransactionDirection.DEBIT.name
    val title = transaction.merchantName
        ?: transaction.senderName
        ?: transaction.appName

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                transaction.appName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isDebit) extended.debitContainer else extended.creditContainer
        ) {
            Text(
                text = "${if (isDebit) "-" else "+"} ${formatCurrencyCompact(transaction.amountValue())}",
                color = if (isDebit) extended.debitText else extended.creditText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium.tabularFigures(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
    StatusBadge(transaction)
}

@Composable
private fun StatusBadge(transaction: UpiTransaction) {
    val extended = LocalExtendedColors.current
    val isPending = transaction.aiStatus == AiStatus.PENDING.name
    val label = if (isPending) "Pending" else transaction.aiEngineUsed
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isPending) {
            extended.aiAccent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isPending) extended.aiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun InspectorSection(title: String, text: String, copyable: Boolean = false) {
    val extended = LocalExtendedColors.current
    val clipboard = LocalClipboardManager.current

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (copyable) {
                IconButton(onClick = { clipboard.setText(AnnotatedString(text)) }) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "Copy",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = text,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CategoryOverrideChips(
    current: TransactionCategory,
    onSelect: (TransactionCategory) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Edit Category",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        TransactionCategory.entries.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { category ->
                    InspectorCategoryPill(
                        label = category.displayName,
                        selected = category == current,
                        onClick = { onSelect(category) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun InspectorCategoryPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else extended.cardBorder
        ),
        onClick = onClick,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
