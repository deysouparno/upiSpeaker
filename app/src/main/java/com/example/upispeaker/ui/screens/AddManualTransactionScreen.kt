package com.example.upispeaker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.data.CategorizationStatus
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.tabularFigures
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CREDIT_MEDIUMS = listOf(
    "Cash", "Google Pay", "PhonePe", "Paytm", "BHIM", "Navi", "Other UPI"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionOptionSheet(
    onDismiss: () -> Unit,
    onSelect: (TransactionDirection) -> Unit,
    onImportSms: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Add transaction",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            AddOptionRow(
                label = "Add Expense",
                subtitle = "Log an offline or cash expense",
                sign = "−",
                color = LocalExtendedColors.current.debitText,
                container = LocalExtendedColors.current.debitContainer,
                onClick = { onSelect(TransactionDirection.DEBIT) }
            )
            AddOptionRow(
                label = "Add Payment Received",
                subtitle = "Log a cash or manual payment received",
                sign = "+",
                color = LocalExtendedColors.current.creditText,
                container = LocalExtendedColors.current.creditContainer,
                onClick = { onSelect(TransactionDirection.CREDIT) }
            )
            AddOptionRow(
                label = "Import from SMS",
                subtitle = "Pick a received bank message and add it automatically",
                sign = "SMS",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                container = MaterialTheme.colorScheme.primaryContainer,
                signFontSize = 13.sp,
                onClick = onImportSms
            )
        }
    }
}

@Composable
private fun AddOptionRow(
    label: String,
    subtitle: String,
    sign: String,
    color: Color,
    container: Color,
    signFontSize: androidx.compose.ui.unit.TextUnit = 20.sp,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = RoundedCornerShape(10.dp), color = container) {
                Text(
                    sign,
                    color = color,
                    fontWeight = FontWeight.Bold,
                    fontSize = signFontSize,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddManualTransactionScreen(
    type: TransactionDirection,
    onBack: () -> Unit,
    onSave: (UpiTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDebit = type == TransactionDirection.DEBIT
    var amountText by rememberSaveable { mutableStateOf("") }
    var selectedDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var category by rememberSaveable { mutableStateOf(TransactionCategory.MONEY_TRANSFER) }
    var note by rememberSaveable { mutableStateOf("") }
    var sender by rememberSaveable { mutableStateOf("") }
    var medium by rememberSaveable { mutableStateOf("Cash") }
    var showDatePicker by remember { mutableStateOf(false) }

    val amount = amountText.toDoubleOrNull() ?: 0.0
    val canSave = amount > 0.0

    Column(modifier = modifier.fillMaxSize()) {
        FormTopBar(
            title = if (isDebit) "Add Expense" else "Add Payment Received",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AmountInput(amountText = amountText, onAmountChange = { amountText = it })
            DateTimeField(
                dateMillis = selectedDateMillis,
                onClick = { showDatePicker = true }
            )
            if (isDebit) {
                CategoryChips(selected = category, onSelect = { category = it })
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Merchant or note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = sender,
                    onValueChange = { sender = it },
                    label = { Text("Sender name or phone number") },
                    placeholder = { Text("Optional, defaults to Cash") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                MediumSelector(selected = medium, onSelect = { medium = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        SaveButton(
            enabled = canSave,
            onClick = {
                onSave(
                    buildManualTransaction(
                        type = type,
                        amount = amount,
                        category = category,
                        note = note,
                        sender = sender,
                        medium = medium,
                        dateMillis = selectedDateMillis
                    )
                )
            }
        )
    }

    if (showDatePicker) {
        TransactionDatePicker(
            onDismiss = { showDatePicker = false },
            onConfirm = { millis ->
                selectedDateMillis = millis
                showDatePicker = false
            }
        )
    }
}

private fun buildManualTransaction(
    type: TransactionDirection,
    amount: Double,
    category: TransactionCategory,
    note: String,
    sender: String,
    medium: String,
    dateMillis: Long?
): UpiTransaction {
    val date = dateMillis
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        ?: LocalDate.now()
    val timestamp = date
        .atTime(LocalTime.now())
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    return UpiTransaction(
        appName = if (type == TransactionDirection.DEBIT) "Manual" else medium,
        amount = String.format(Locale.US, "%.2f", amount),
        rawInterceptedText = "Manual entry",
        direction = type.name,
        merchantName = if (type == TransactionDirection.DEBIT) note.trim().ifBlank { null } else null,
        senderName = if (type == TransactionDirection.CREDIT) sender.trim().ifBlank { null } else null,
        category = if (type == TransactionDirection.DEBIT) {
            category.name
        } else {
            TransactionCategory.MONEY_TRANSFER.name
        },
        categorizationStatus = CategorizationStatus.MANUAL.name,
        isManual = true,
        timestamp = timestamp
    )
}

@Composable
private fun FormTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AmountInput(amountText: String, onAmountChange: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "₹",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.size(8.dp))
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("""\d{0,9}(\.\d{0,2})?"""))) {
                        onAmountChange(input)
                    }
                },
                placeholder = { Text("0") },
                textStyle = MaterialTheme.typography.headlineLarge.tabularFigures(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DateTimeField(dateMillis: Long?, onClick: () -> Unit) {
    val date = dateMillis
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        ?: LocalDate.now()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Date & time", style = MaterialTheme.typography.bodyLarge)
            Text(
                "${date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))} • now",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CategoryChips(selected: TransactionCategory, onSelect: (TransactionCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        TransactionCategory.entries.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { category ->
                    SelectablePill(
                        label = category.displayName,
                        selected = category == selected,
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
private fun MediumSelector(selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Received via", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        CREDIT_MEDIUMS.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { medium ->
                    SelectablePill(
                        label = medium,
                        selected = medium == selected,
                        onClick = { onSelect(medium) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SelectablePill(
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
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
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

@Composable
private fun SaveButton(enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .height(52.dp)
    ) {
        Text("Save", style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDatePicker(onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    val state = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let(onConfirm) ?: onDismiss() }
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(state = state)
    }
}
