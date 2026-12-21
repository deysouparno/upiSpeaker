package com.example.upispeaker.core.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.CustomCategoryEntity
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.ui.CustomCategoryIconKeys
import com.example.upispeaker.core.ui.categoryIcon
import com.example.upispeaker.core.ui.customCategoryIcon
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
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
    onImportSms: () -> Unit,
    /** Only apps with a dedicated paste page pass this; the row is hidden otherwise. */
    onPasteSms: (() -> Unit)? = null,
    /** Only apps that own the QR feature (speaker) pass this; the row is hidden otherwise. */
    onAddQr: (() -> Unit)? = null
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
                label = "Add Cash Received",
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
            val pasteSms = onPasteSms
            if (pasteSms != null) {
                AddOptionRow(
                    label = "Paste SMS",
                    subtitle = "Paste a bank message, check the details, then add it",
                    sign = "TXT",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    signFontSize = 13.sp,
                    onClick = pasteSms
                )
            }
            val addQr = onAddQr
            if (addQr != null) {
                AddOptionRow(
                    label = "Add UPI QR",
                    subtitle = "Save a UPI ID and show its QR standee",
                    sign = "QR",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    signFontSize = 13.sp,
                    onClick = addQr
                )
            }
        }
    }
}

@Composable
private fun AddOptionRow(
    label: String,
    subtitle: String,
    sign: String,
    color: androidx.compose.ui.graphics.Color,
    container: androidx.compose.ui.graphics.Color,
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

/**
 * Fast manual entry for an expense or a cash payment received.
 *
 * Expenses can be filed under one of the fixed [TransactionCategory] values or under a
 * user-created [CustomCategoryEntity]. The two live in separate sections and the saved row
 * keeps them separate too: a custom entry stores MISCELLANEOUS in `category` and the
 * user's name in `customCategoryName`, so nothing downstream ever sees an unknown enum.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddManualTransactionScreen(
    type: TransactionDirection,
    onBack: () -> Unit,
    onSave: (UpiTransaction) -> Unit,
    modifier: Modifier = Modifier,
    /** When set, the form edits this row instead of creating a new one. */
    editingTransaction: UpiTransaction? = null,
    customCategories: List<CustomCategoryEntity> = emptyList(),
    onCreateCustomCategory: (name: String, iconKey: String) -> Unit = { _, _ -> },
    onDeleteCustomCategory: (CustomCategoryEntity) -> Unit = {}
) {
    val isDebit = type == TransactionDirection.DEBIT
    val isEditing = editingTransaction != null
    var amountText by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.amount?.let(::amountForInput) ?: "")
    }
    var selectedDateMillis by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.timestamp)
    }
    var category by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.category
                ?.let { name -> TransactionCategory.entries.firstOrNull { it.name == name } }
                ?: TransactionCategory.MONEY_TRANSFER
        )
    }
    var customCategoryId by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.customCategoryName
                ?.let { name -> customCategories.firstOrNull { it.name == name }?.id }
        )
    }
    var note by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(
            if (editingTransaction?.direction == TransactionDirection.DEBIT.name) {
                editingTransaction.merchantName.orEmpty()
            } else {
                ""
            }
        )
    }
    var sender by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(
            if (editingTransaction?.direction == TransactionDirection.CREDIT.name) {
                editingTransaction.senderName.orEmpty()
            } else {
                ""
            }
        )
    }
    var medium by rememberSaveable(editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.appName?.takeIf { it in CREDIT_MEDIUMS } ?: "Cash"
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCustomCategoryDialog by remember { mutableStateOf(false) }

    val amount = amountText.toDoubleOrNull() ?: 0.0
    val canSave = amount > 0.0
    // A deleted custom category must not keep the fixed pills in an unselected state.
    val selectedCustom = customCategories.firstOrNull { it.id == customCategoryId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        FormTopBar(
            title = when {
                isEditing && isDebit -> "Edit Expense"
                isEditing -> "Edit Payment"
                isDebit -> "Add Expense"
                else -> "Add Cash Received"
            },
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
            if (isEditing && editingTransaction?.source != TransactionSource.MANUAL_ENTRY) {
                CapturedEditBanner()
            }

            HeroAmountInput(
                value = amountText,
                onValueChange = { amountText = it }
            )

            DetailsCard(
                dateMillis = selectedDateMillis,
                onDateClick = { showDatePicker = true },
                isDebit = isDebit,
                value = if (isDebit) note else sender,
                onValueChange = { if (isDebit) note = it else sender = it },
                placeholder = if (isDebit) {
                    "Merchant or note (optional)"
                } else {
                    "Sender name or phone number (optional)"
                }
            )

            if (isDebit) {
                CategoryPicker(
                    selected = category,
                    selectedCustomId = selectedCustom?.id,
                    customCategories = customCategories,
                    onSelectFixed = {
                        category = it
                        customCategoryId = null
                    },
                    onSelectCustom = { customCategoryId = it.id },
                    onAddCustom = { showCustomCategoryDialog = true },
                    onDeleteCustom = onDeleteCustomCategory
                )
            } else {
                MediumSelector(selected = medium, onSelect = { medium = it })
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        SaveBar(
            enabled = canSave,
            amount = amount,
            isEditing = isEditing,
            onClick = {
                onSave(
                    buildManualTransaction(
                        type = type,
                        amount = amount,
                        category = category,
                        customCategoryName = selectedCustom?.name,
                        note = note,
                        sender = sender,
                        medium = medium,
                        dateMillis = selectedDateMillis,
                        editing = editingTransaction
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

    if (showCustomCategoryDialog) {
        CustomCategoryDialog(
            onDismiss = { showCustomCategoryDialog = false },
            onCreate = { name, iconKey ->
                onCreateCustomCategory(name, iconKey)
                showCustomCategoryDialog = false
            }
        )
    }
}

private fun buildManualTransaction(
    type: TransactionDirection,
    amount: Double,
    category: TransactionCategory,
    customCategoryName: String?,
    note: String,
    sender: String,
    medium: String,
    dateMillis: Long?,
    editing: UpiTransaction? = null
): UpiTransaction {
    val date = dateMillis
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        ?: LocalDate.now()
    val timestamp = date
        .atTime(LocalTime.now())
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
    val isDebit = type == TransactionDirection.DEBIT

    // A custom name never enters the enum: the fixed column stays a valid value.
    val fixedCategory = if (isDebit) {
        if (customCategoryName != null) TransactionCategory.MISCELLANEOUS.name else category.name
    } else {
        TransactionCategory.MONEY_TRANSFER.name
    }
    val categorySource = if (isDebit && customCategoryName != null) {
        UpiTransaction.CATEGORY_SOURCE_CUSTOM
    } else {
        UpiTransaction.CATEGORY_SOURCE_FIXED
    }
    val customName = if (isDebit) customCategoryName else null
    val formattedAmount = String.format(Locale.US, "%.2f", amount)

    if (editing != null) {
        // Source-aware mutability: only the user-visible fields change. rawText,
        // secondaryRawText, source and the merge flags are deliberately untouched.
        return editing.copy(
            appName = if (isDebit) editing.appName else medium,
            amount = formattedAmount,
            merchantName = if (isDebit) note.trim().ifBlank { null } else null,
            senderName = if (isDebit) null else sender.trim().ifBlank { null },
            category = fixedCategory,
            categorySource = categorySource,
            customCategoryName = customName,
            timestamp = timestamp,
            isEdited = true
        )
    }

    return UpiTransaction(
        appName = if (isDebit) "Manual" else medium,
        amount = formattedAmount,
        rawInterceptedText = "Manual entry",
        direction = type.name,
        merchantName = if (isDebit) note.trim().ifBlank { null } else null,
        senderName = if (isDebit) null else sender.trim().ifBlank { null },
        category = fixedCategory,
        categorySource = categorySource,
        customCategoryName = customName,
        categorizationStatus = CategorizationStatus.MANUAL.name,
        isManual = true,
        timestamp = timestamp
    )
}

/** "1452.00" -> "1452": the edit field opens without trailing zeros. */
private fun amountForInput(raw: String): String {
    val value = raw.toDoubleOrNull() ?: return raw
    return if (value % 1.0 == 0.0) value.toLong().toString() else raw
}

/** Shown when editing a row that was captured automatically. */
@Composable
private fun CapturedEditBanner() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Captured automatically - edit if the amount or sender was misread.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun FormTopBar(title: String, onBack: () -> Unit) {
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
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

/**
 * Borderless hero amount: a ₹ prefix tightly paired with an oversized tabular number.
 *
 * `BasicTextField` keeps it a single editable line with the brand-colored cursor; the
 * muted "0" placeholder is offset by the cursor width so the caret never sits on it.
 */
@Composable
private fun HeroAmountInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val extended = LocalExtendedColors.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    BasicTextField(
        value = value,
        onValueChange = { onValueChange(normalizeAmountInput(it)) },
        textStyle = TextStyle(
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            fontFeatureSettings = "tnum"
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = true,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp)
            .focusRequester(focusRequester),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₹",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = "0",
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            color = extended.textMuted,
                            // Keep the caret (2dp) clear of the placeholder glyph.
                            modifier = Modifier.padding(start = 3.dp)
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
}

/**
 * Keeps the amount a valid decimal while typing: one dot, at most two decimals, and no
 * redundant leading zero glued in front of the first significant digit ("05" → "5").
 */
internal fun normalizeAmountInput(raw: String): String {
    if (raw.isEmpty()) return ""
    val builder = StringBuilder()
    var dotSeen = false
    for (ch in raw) {
        when {
            ch.isDigit() -> builder.append(ch)
            ch == '.' && !dotSeen -> {
                dotSeen = true
                builder.append(ch)
            }
        }
    }
    var value = builder.toString()
    if (value.isEmpty()) return ""
    if (dotSeen) {
        value = value.substringBefore('.') + "." + value.substringAfter('.', "").take(2)
    }
    val stripped = value.trimStart('0')
    return when {
        stripped.isEmpty() ->
            if (value.contains('.')) "0." + value.substringAfter('.').take(2) else "0"
        stripped.startsWith('.') -> "0$stripped"
        else -> stripped
    }
}

/** Date + merchant/note in one card separated by a hairline. */
@Composable
private fun DetailsCard(
    dateMillis: Long?,
    onDateClick: () -> Unit,
    isDebit: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val date = dateMillis
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        ?: LocalDate.now()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDateClick)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Date & time",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = date.format(
                            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())
                        ) + " • now",
                        style = MaterialTheme.typography.labelMedium.tabularFigures(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isDebit) Icons.AutoMirrored.Rounded.Notes else Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        Box {
                            if (value.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }
        }
    }
}

/** Fixed categories first, then the user's own, with their own header and add action. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryPicker(
    selected: TransactionCategory,
    selectedCustomId: Long?,
    customCategories: List<CustomCategoryEntity>,
    onSelectFixed: (TransactionCategory) -> Unit,
    onSelectCustom: (CustomCategoryEntity) -> Unit,
    onAddCustom: () -> Unit,
    onDeleteCustom: (CustomCategoryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Category",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TransactionCategory.entries
                // Cashback is never something the user logs by hand.
                .filter { it != TransactionCategory.CASHBACK }
                .forEach { category ->
                    CategoryPill(
                        label = category.displayName,
                        icon = categoryIcon(category),
                        selected = selectedCustomId == null && category == selected,
                        onClick = { onSelectFixed(category) }
                    )
                }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Your Categories",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = onAddCustom,
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text("+ Add", color = MaterialTheme.colorScheme.primary)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (customCategories.isEmpty()) {
                CreateCustomCategoryChip(onClick = onAddCustom)
            } else {
                customCategories.forEach { custom ->
                    CustomCategoryPill(
                        category = custom,
                        selected = custom.id == selectedCustomId,
                        onClick = { onSelectCustom(custom) },
                        onDelete = { onDeleteCustom(custom) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .height(38.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CustomCategoryPill(
    category: CustomCategoryEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .height(38.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = if (selected) 4.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = customCategoryIcon(category.iconKey),
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = category.name,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
            if (selected) {
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Delete ${category.name}",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/** Dashed placeholder shown when the user has no custom categories yet. */
@Composable
private fun CreateCustomCategoryChip(onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(shape)
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    color = outline,
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 5.dp.toPx())
                        )
                    ),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "Create custom category",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** Name + icon picker for a new custom category. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, iconKey: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var iconKey by rememberSaveable { mutableStateOf(CustomCategoryIconKeys.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g., Milk, Packaging, Maid") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomCategoryIconKeys.forEach { key ->
                        val selected = key == iconKey
                        Surface(
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { iconKey = key }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = customCategoryIcon(key),
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim(), iconKey) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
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

/** Pinned save bar: stays above the keyboard and the gesture bar. */
@Composable
private fun SaveBar(enabled: Boolean, amount: Double, isEditing: Boolean, onClick: () -> Unit) {
    val extended = LocalExtendedColors.current
    Surface(color = MaterialTheme.colorScheme.background) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContentColor = extended.textMuted
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding()
                .height(52.dp)
        ) {
            Text(
                text = when {
                    isEditing -> "Save Changes"
                    enabled -> "Save ${formatCurrencyCompact(amount)}"
                    else -> "Save"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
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
