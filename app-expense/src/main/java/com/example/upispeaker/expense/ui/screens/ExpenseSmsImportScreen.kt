package com.example.upispeaker.expense.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter
import com.example.upispeaker.core.ui.components.SegmentedFilter
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.AmountPillStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SMS import built only from notifications the listener captured.
 *
 * No READ_SMS, no inbox query: captured payments are already in the ledger, and
 * payment-like messages the strict parser could not classify wait in Needs review until
 * the user confirms or dismisses them.
 */
@Composable
fun SmsImportScreen(
    onBack: () -> Unit,
    transactions: List<UpiTransaction>,
    reviewCandidates: List<SmsReviewEntity>,
    onConfirmReview: (SmsReviewEntity, String, TransactionDirection) -> Unit,
    onDismissReview: (SmsReviewEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val captured = remember(transactions) {
        transactions.filter { it.source == TransactionSource.SMS_IMPORT }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                "Import from SMS",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        SegmentedFilter(
            options = listOf("Transactions", "Needs review (${reviewCandidates.size})"),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        )
        if (tab == 0) {
            CapturedList(captured, Modifier.fillMaxSize())
        } else {
            ReviewList(
                candidates = reviewCandidates,
                onConfirm = onConfirmReview,
                onDismiss = onDismissReview,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun CapturedList(transactions: List<UpiTransaction>, modifier: Modifier = Modifier) {
    if (transactions.isEmpty()) {
        EmptyState(
            "No SMS payments captured yet",
            "Enable notification access. Bank SMS alerts appear here after the listener " +
                "adds them - there is no inbox history to backfill.",
            modifier
        )
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(transactions, key = { it.id }) { transaction ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, LocalExtendedColors.current.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                transaction.appName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                smsDateFormatter.format(Date(transaction.timestamp)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                "Already added",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        "${transaction.direction} ${formatCurrencyCompact(transaction.amount.toDoubleOrNull() ?: 0.0)}",
                        style = AmountPillStyle.tabularFigures(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        SmsTransactionFilter.maskAccountNumbers(transaction.rawInterceptedText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewList(
    candidates: List<SmsReviewEntity>,
    onConfirm: (SmsReviewEntity, String, TransactionDirection) -> Unit,
    onDismiss: (SmsReviewEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (candidates.isEmpty()) {
            item { EmptyState("Nothing to review", "Unclear bank messages wait here.", Modifier) }
        }
        items(candidates, key = { it.id }) { candidate ->
            var amount by rememberSaveable(candidate.id) {
                mutableStateOf(candidate.suggestedAmount.orEmpty())
            }
            var direction by rememberSaveable(candidate.id) {
                mutableStateOf(candidate.suggestedDirection)
            }
            val normalized = SmsTransactionFilter.normalizeAmount(amount)
            val selected = direction
                ?.let { runCatching { TransactionDirection.valueOf(it) }.getOrNull() }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, LocalExtendedColors.current.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        candidate.sender,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        candidate.maskedBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = amount.isNotBlank() && normalized == null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransactionDirection.entries.forEach { option ->
                            FilterChip(
                                selected = selected == option,
                                onClick = { direction = option.name },
                                label = {
                                    Text(
                                        if (option == TransactionDirection.DEBIT) "Debit" else "Credit"
                                    )
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val value = normalized ?: return@Button
                                val dir = selected ?: return@Button
                                onConfirm(candidate, value, dir)
                            },
                            enabled = normalized != null && selected != null,
                            modifier = Modifier.weight(1f)
                        ) { Text("Confirm") }
                        TextButton(
                            onClick = { onDismiss(candidate) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.MarkEmailRead,
                contentDescription = null,
                tint = LocalExtendedColors.current.textMuted,
                modifier = Modifier.size(32.dp)
            )
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val smsDateFormatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
