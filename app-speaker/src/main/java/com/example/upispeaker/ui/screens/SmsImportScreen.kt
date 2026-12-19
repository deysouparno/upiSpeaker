package com.example.upispeaker.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.IncomingPayment
import com.example.upispeaker.core.txinterceptor.PaymentMergePolicy
import com.example.upispeaker.core.txinterceptor.parsing.InboxSms
import com.example.upispeaker.core.txinterceptor.parsing.ParsedSmsTransaction
import com.example.upispeaker.core.txinterceptor.parsing.SmsInboxReader
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter
import com.example.upispeaker.core.txinterceptor.parsing.senderLabel
import com.example.upispeaker.core.ui.components.SegmentedFilter
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.AmountPillStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lets the user turn an already-received bank SMS into a transaction.
 *
 * The app normally reads SMS notifications; this screen is the only place that touches
 * the SMS inbox, and it needs the READ_SMS runtime permission. Every row is parsed by the
 * same [SmsTransactionFilter] as the notification path, then inserted as PENDING_AI so the
 * foreground Gemini Nano run can categorize it like an automatically captured transaction.
 */
@Composable
fun SmsImportScreen(
    onBack: () -> Unit,
    onPick: (UpiTransaction) -> Unit,
    modifier: Modifier = Modifier,
    existingTransactions: List<UpiTransaction> = emptyList()
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasReadSmsPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    LaunchedEffect(Unit) {
        if (!granted) permissionLauncher.launch(Manifest.permission.READ_SMS)
    }

    var loading by remember { mutableStateOf(true) }
    var messages by remember { mutableStateOf(emptyList<InboxSms>()) }
    // Filtered by default: "all messages" is the escape hatch for bank wording we can't
    // parse yet, not the normal view.
    var showAll by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(granted, showAll) {
        if (!granted) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        messages = SmsInboxReader.load(context, includeUnparsed = showAll)
        loading = false
    }

    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
    ) {
        ImportTopBar(onBack = onBack)
        if (granted) {
            SegmentedFilter(
                options = listOf("Transactions", "All messages"),
                selectedIndex = if (showAll) 1 else 0,
                onSelect = { showAll = it == 1 },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        when {
            !granted -> SmsPermissionPrompt(
                onGrant = { permissionLauncher.launch(Manifest.permission.READ_SMS) },
                onOpenSettings = { context.openAppSettings() }
            )
            loading -> CenterBox { CircularProgressIndicator() }
            messages.isEmpty() -> CenterBox {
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
                    Text(
                        if (showAll) {
                            "No messages found in the inbox."
                        } else {
                            "No transaction messages found in the inbox."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = if (showAll) {
                            "Showing every message in the inbox. Pick one only if it is a " +
                                "payment; rows without a readable amount can't be imported."
                        } else {
                            "Tap a message to add it as a transaction. Only messages with a " +
                                "detected amount are listed; the on-device AI then picks the category."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(messages) { sms ->
                    // Reverse check: this SMS may already be in the ledger as a UPI credit.
                    val draft = sms.draft()
                    val alreadyRecorded = draft != null &&
                        PaymentMergePolicy.isAlreadyRecorded(sms.toIncoming(draft), existingTransactions)
                    InboxSmsCard(sms = sms, alreadyRecorded = alreadyRecorded) { picked ->
                        scope.launch {
                            onPick(sms.toTransaction(picked))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportTopBar(onBack: () -> Unit) {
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
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun SmsPermissionPrompt(onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Read messages to import a transaction",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "The app reads the message list only on this screen, with your permission. " +
                "Nothing is uploaded — messages are parsed on-device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onGrant, modifier = Modifier.fillMaxWidth()) {
            Text("Allow message access")
        }
        TextButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Open app settings")
        }
    }
}

@Composable
private fun InboxSmsCard(
    sms: InboxSms,
    alreadyRecorded: Boolean,
    onPick: (ParsedSmsTransaction) -> Unit
) {
    val extended = LocalExtendedColors.current
    // Strict parse, or the best-effort fallback for "all messages" rows.
    val draft = sms.draft()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        onClick = { draft?.let(onPick) },
        enabled = draft != null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        senderLabel(sms.sender),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        smsDateFormatter.format(Date(sms.timestamp)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (alreadyRecorded) {
                        Spacer(modifier = Modifier.height(3.dp))
                        // Muted badge: still tappable, in case it really was a second payment.
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "Already recorded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (draft == null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "No amount",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = AmountPillStyle,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    val isDebit = draft.direction == TransactionDirection.DEBIT
                    val amount = draft.amount.toDoubleOrNull() ?: 0.0
                    Surface(
                        shape = RoundedCornerShape(8.dp),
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
            }
            Text(
                sms.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Strict parse, falling back to best-effort extraction for unfiltered messages. */
private fun InboxSms.draft(): ParsedSmsTransaction? =
    parsed ?: SmsTransactionFilter.parseLenient(body)

/** The dedupe view of this inbox message, checked against the ledger before import. */
private fun InboxSms.toIncoming(draft: ParsedSmsTransaction) = IncomingPayment(
    direction = draft.direction.name,
    amount = draft.amount,
    timestamp = timestamp,
    source = TransactionSource.SMS_IMPORT,
    utrRef = draft.upiRefId
)

private val smsDateFormatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

private fun Context.hasReadSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
    )
}

private fun InboxSms.toTransaction(
    draft: ParsedSmsTransaction
): UpiTransaction {
    val direction = draft.direction
    val isDebit = direction == TransactionDirection.DEBIT
    val name = draft.merchantOrVpa

    return UpiTransaction(
        appName = senderLabel(sender),
        amount = draft.amount,
        rawInterceptedText = draft.maskedMessage,
        source = TransactionSource.SMS_IMPORT,
        rawText = draft.maskedMessage,
        utrRef = draft.upiRefId,
        direction = direction.name,
        merchantName = if (isDebit) name else null,
        senderName = if (isDebit) null else name,
        vpa = draft.vpa,
        upiRefId = draft.upiRefId,
        category = TransactionCategory.MONEY_TRANSFER.name,
        // :app-speaker runs no categorizer, so the row is complete as soon as it is imported.
        categorizationStatus = CategorizationStatus.AI_DONE.name,
        aiEngineUsed = UpiTransaction.AI_ENGINE_SPEAKER,
        timestamp = timestamp
    )
}
