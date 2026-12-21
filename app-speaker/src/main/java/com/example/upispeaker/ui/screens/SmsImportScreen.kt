package com.example.upispeaker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.AlertDialog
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
import com.example.upispeaker.core.database.SmsSenderRuleEntity
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter
import com.example.upispeaker.core.ui.components.SegmentedFilter
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.AmountPillStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import com.example.upispeaker.ui.components.reviewReasonLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SMS import built only from notifications the listener captured.
 *
 * There is no inbox permission and no inbox query here: the Transactions tab shows
 * payments already captured by the listener ("Already added"), and the Needs review tab
 * shows payment-like SMS notifications the strict parser would not auto-add. A review
 * row becomes a payment only after the user confirms it.
 */
@Composable
fun SmsImportScreen(
    onBack: () -> Unit,
    onPasteSms: () -> Unit,
    transactions: List<UpiTransaction>,
    reviewCandidates: List<SmsReviewEntity>,
    learnedRules: List<SmsSenderRuleEntity>,
    onConfirmReview: (SmsReviewEntity, String, TransactionDirection, Boolean) -> Unit,
    onDismissReview: (SmsReviewEntity) -> Unit,
    onRememberSender: (String) -> Unit,
    onDeleteLearnedRule: (SmsSenderRuleEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Offered only after a candidate was confirmed.
    var rememberPrompt by remember { mutableStateOf<String?>(null) }

    val captured = remember(transactions) {
        transactions
            .filter { it.source == TransactionSource.SMS_IMPORT }
            .sortedByDescending { it.timestamp }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
    ) {
        ImportTopBar(onBack = onBack, onPasteSms = onPasteSms)
        SegmentedFilter(
            options = listOf("Transactions", "Needs review (${reviewCandidates.size})"),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        if (tab == 0) {
            CapturedTransactions(
                transactions = captured,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            ReviewQueue(
                candidates = reviewCandidates,
                learnedRules = learnedRules,
                onConfirm = { candidate, amount, direction ->
                    onConfirmReview(candidate, amount, direction, false)
                    rememberPrompt = candidate.sender
                },
                onDismiss = onDismissReview,
                onDeleteLearnedRule = onDeleteLearnedRule,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    rememberPrompt?.let { sender ->
        AlertDialog(
            onDismissRequest = { rememberPrompt = null },
            title = { Text("Remember this format from this sender?") },
            text = {
                Text(
                    "You can remember $sender's format on this device. It only helps " +
                        "detect future messages from $sender - amount, direction, OTP, " +
                        "balance and duplicate checks still apply."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRememberSender(sender)
                    rememberPrompt = null
                }) { Text("Remember") }
            },
            dismissButton = {
                TextButton(onClick = { rememberPrompt = null }) { Text("Not now") }
            }
        )
    }
}

@Composable
private fun ImportTopBar(onBack: () -> Unit, onPasteSms: () -> Unit) {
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
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onPasteSms) { Text("Paste SMS") }
    }
}

@Composable
private fun CapturedTransactions(
    transactions: List<UpiTransaction>,
    modifier: Modifier = Modifier
) {
    if (transactions.isEmpty()) {
        EmptyImportState(
            title = "No SMS payments captured yet",
            body = "Enable notification access. Bank SMS notifications will appear here " +
                "after the listener adds them - there is no inbox history to backfill.",
            modifier = modifier
        )
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Payments captured from bank SMS notifications. Rows already in " +
                    "the ledger are marked \"Already added\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(transactions, key = { it.id }) { transaction ->
            CapturedTransactionCard(transaction)
        }
    }
}

@Composable
private fun CapturedTransactionCard(transaction: UpiTransaction) {
    val extended = LocalExtendedColors.current
    val isDebit = transaction.direction == TransactionDirection.DEBIT.name
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        transaction.appName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                        text = "Already added",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isDebit) extended.debitContainer else extended.creditContainer
                ) {
                    Text(
                        text = "${if (isDebit) "-" else "+"} " +
                            formatCurrencyCompact(transaction.amount.toDoubleOrNull() ?: 0.0),
                        color = if (isDebit) extended.debitText else extended.creditText,
                        style = AmountPillStyle.tabularFigures(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                SmsTransactionFilter.maskAccountNumbers(transaction.rawInterceptedText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReviewQueue(
    candidates: List<SmsReviewEntity>,
    learnedRules: List<SmsSenderRuleEntity>,
    onConfirm: (SmsReviewEntity, String, TransactionDirection) -> Unit,
    onDismiss: (SmsReviewEntity) -> Unit,
    onDeleteLearnedRule: (SmsSenderRuleEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Payment-like messages that could not be classified safely. " +
                    "Nothing here is announced or counted until you confirm it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (candidates.isEmpty()) {
            item {
                EmptyImportState(
                    title = "Nothing to review",
                    body = "Unclear bank messages will appear here instead of being guessed."
                )
            }
        } else {
            items(candidates, key = { it.id }) { candidate ->
                ReviewCard(
                    candidate = candidate,
                    onConfirm = onConfirm,
                    onDismiss = onDismiss
                )
            }
        }
        if (learnedRules.isNotEmpty()) {
            item {
                Text(
                    text = "Remembered sender formats",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            items(learnedRules, key = { "rule-${it.sender}" }) { rule ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rule.sender,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteLearnedRule(rule) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete remembered format for ${rule.sender}"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(
    candidate: SmsReviewEntity,
    onConfirm: (SmsReviewEntity, String, TransactionDirection) -> Unit,
    onDismiss: (SmsReviewEntity) -> Unit
) {
    var amount by rememberSaveable(candidate.id) {
        mutableStateOf(candidate.suggestedAmount.orEmpty())
    }
    var direction by rememberSaveable(candidate.id) {
        mutableStateOf(candidate.suggestedDirection)
    }
    val normalized = SmsTransactionFilter.normalizeAmount(amount)
    val selectedDirection = direction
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        candidate.sender,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        smsDateFormatter.format(Date(candidate.capturedAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    reviewReasonLabel(candidate.reason),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
                        selected = selectedDirection == option,
                        onClick = { direction = option.name },
                        label = {
                            Text(if (option == TransactionDirection.DEBIT) "Debit" else "Credit")
                        }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val dir = selectedDirection ?: return@Button
                        val value = normalized ?: return@Button
                        onConfirm(candidate, value, dir)
                    },
                    enabled = normalized != null && selectedDirection != null,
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

@Composable
private fun EmptyImportState(
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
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
