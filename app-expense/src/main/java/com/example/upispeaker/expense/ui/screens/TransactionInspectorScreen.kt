package com.example.upispeaker.expense.ui.screens

import android.content.ClipData

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.ui.amountValue
import com.example.upispeaker.core.ui.categoryEnum
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.AmountPillStyle
import kotlinx.coroutines.launch
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import java.util.Locale

/**
 * Full-screen transaction inspector.
 *
 * It replaced the old modal bottom sheet because a sheet cannot reliably keep a focused
 * text field above the keyboard. Everything here is inset-aware: the whole column lifts
 * with the IME, the content scrolls, and the Save bar stays reachable while typing.
 */
@Composable
fun TransactionInspectorScreen(
    transaction: UpiTransaction,
    onBack: () -> Unit,
    onRerunAi: (UpiTransaction) -> Unit,
    onSave: (
        amount: String,
        merchantName: String,
        category: TransactionCategory,
        remember: Boolean
    ) -> Unit,
    onDelete: (UpiTransaction) -> Unit = {}
) {
    val isDebit = transaction.direction == TransactionDirection.DEBIT.name
    val remoteName = transaction.merchantName ?: transaction.senderName.orEmpty()

    var amountText by remember(transaction.id) { mutableStateOf(transaction.amount) }
    var merchantName by remember(transaction.id) { mutableStateOf(remoteName) }
    var category by remember(transaction.id) { mutableStateOf(transaction.categoryEnum()) }
    var rememberRule by remember(transaction.id) { mutableStateOf(true) }
    // Once the user edits, live Room updates (AI telemetry landing) must not overwrite them.
    var edited by remember(transaction.id) { mutableStateOf(false) }

    LaunchedEffect(remoteName) { if (!edited) merchantName = remoteName }
    LaunchedEffect(transaction.category) { if (!edited) category = transaction.categoryEnum() }

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val amountValue = amountText.toDoubleOrNull() ?: 0.0
    val submit: () -> Unit = {
        keyboard?.hide()
        focusManager.clearFocus()
        onSave(
            String.format(Locale.US, "%.2f", amountValue),
            merchantName,
            category,
            rememberRule
        )
    }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Lifts the whole screen above the keyboard and clears the gesture nav bar.
            .windowInsetsPadding(
                WindowInsets.ime
                    .union(WindowInsets.navigationBars)
                    .only(WindowInsetsSides.Bottom)
            )
    ) {
        InspectorTopBar(onBack = onBack, onDelete = { onDelete(transaction) })
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InspectorHeader(transaction)

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("""\d{0,9}(\.\d{0,2})?"""))) {
                        amountText = input
                    }
                },
                label = { Text("Amount") },
                prefix = { Text("₹") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = merchantName,
                onValueChange = {
                    merchantName = it
                    edited = true
                },
                label = { Text(if (isDebit) "Merchant" else "Sender") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )

            CategoryOverrideChips(
                current = category,
                onSelect = {
                    category = it
                    edited = true
                }
            )

            RememberRuleToggle(
                checked = rememberRule,
                onCheckedChange = { rememberRule = it }
            )

            if (!transaction.isManual) {
                Button(
                    onClick = { onRerunAi(transaction) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Re-run AI Now")
                }
            }

            InspectorSection(
                title = "INTERCEPTED TEXT",
                text = transaction.rawInterceptedText,
                copyable = true
            )
            InspectorSection(
                title = "SENT TO AI MODEL",
                text = transaction.aiPrompt
                    ?: "Not sent to AI yet (runs while this app is open)"
            )
            InspectorSection(
                title = "RECEIVED FROM AI MODEL",
                text = transaction.aiRawOutput ?: "Awaiting AI response..."
            )
            transaction.aiError?.let { error ->
                InspectorSection(title = "AI ERROR", text = error)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Button(
            onClick = submit,
            enabled = merchantName.isNotBlank() && amountValue > 0.0,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp)
        ) {
            Text("Save", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun InspectorTopBar(onBack: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            "Transaction details",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete payment",
                tint = MaterialTheme.colorScheme.error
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

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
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
                    style = AmountPillStyle.tabularFigures(),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        StatusBadge(transaction)
    }
}

@Composable
private fun StatusBadge(transaction: UpiTransaction) {
    val extended = LocalExtendedColors.current
    val isPending = transaction.categorizationStatus == CategorizationStatus.PENDING_AI.name
    val isFailed = transaction.categorizationStatus == CategorizationStatus.AI_FAILED.name
    val label = when {
        isPending -> "Pending AI"
        isFailed -> "AI failed"
        else -> transaction.aiEngineUsed
    }
    val background = when {
        isPending -> extended.aiInsightContainer
        isFailed -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val foreground = when {
        isPending -> extended.aiInsightAccent
        isFailed -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = background,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun InspectorSection(title: String, text: String, copyable: Boolean = false) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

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
                IconButton(onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Copied text", text)))
                    }
                }) {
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
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
private fun RememberRuleToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Remember this for future transactions",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                "Teaches the on-device AI to match this merchant automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CategoryOverrideChips(
    current: TransactionCategory,
    onSelect: (TransactionCategory) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Category",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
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
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        onClick = onClick,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
