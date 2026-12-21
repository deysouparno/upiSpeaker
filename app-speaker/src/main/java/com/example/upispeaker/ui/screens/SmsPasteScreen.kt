package com.example.upispeaker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.sms.SmsImportResult
import com.example.upispeaker.sms.SmsPasteDraft
import com.example.upispeaker.sms.SmsPasteState

/**
 * Full-page paste import.
 *
 * The clipboard is never read automatically: text only enters through the field, and
 * parsing only runs when the user presses Parse. Adding the payment writes directly to
 * the ledger, so this path never triggers TTS.
 */
@Composable
fun SmsPasteScreen(
    onBack: () -> Unit,
    onAddPayment: (SmsPasteDraft, (SmsImportResult) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var state by remember { mutableStateOf(SmsPasteState()) }
    var resultMessage by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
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
                "Paste SMS",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Paste a bank or UPI message. Nothing is read from the clipboard " +
                    "automatically and nothing is saved until you confirm.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = state.input,
                onValueChange = { state = state.editInput(it) },
                label = { Text("SMS text") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth().testTag("sms-paste-input")
            )
            Button(
                onClick = {
                    state = state.parse()
                    resultMessage = null
                },
                enabled = state.input.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("sms-paste-parse")
            ) { Text("Parse") }

            state.statusMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.parsed) {
                PreviewCard(
                    amount = state.amount,
                    onAmountChange = { state = state.editAmount(it) },
                    direction = state.direction,
                    onDirectionChange = { state = state.editDirection(it) },
                    merchant = state.merchantOrVpa.orEmpty(),
                    onMerchantChange = { state = state.editMerchant(it) },
                    reference = state.upiRefId,
                    maskedMessage = state.maskedMessage
                )
                Button(
                    onClick = {
                        val draft = state.confirm()
                        if (draft == null) {
                            resultMessage = "Enter a valid amount and choose debit or credit."
                        } else {
                            onAddPayment(draft) { result ->
                                resultMessage = when (result) {
                                    is SmsImportResult.Added ->
                                        "Payment added to the ledger."

                                    is SmsImportResult.AlreadyAdded ->
                                        "Already added - this payment is already in the ledger."

                                    SmsImportResult.InvalidAmount ->
                                        "Enter a valid amount."
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sms-paste-add")
                ) { Text("Add payment") }
                TextButton(
                    onClick = {
                        state = state.cancel()
                        resultMessage = null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sms-paste-cancel")
                ) { Text("Cancel") }
            }

            resultMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(24.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun PreviewCard(
    amount: String,
    onAmountChange: (String) -> Unit,
    direction: TransactionDirection?,
    onDirectionChange: (TransactionDirection) -> Unit,
    merchant: String,
    onMerchantChange: (String) -> Unit,
    reference: String?,
    maskedMessage: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, LocalExtendedColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Check before adding",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedTextField(
                value = amount,
                onValueChange = onAmountChange,
                label = { Text("Amount") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("sms-paste-amount")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionDirection.entries.forEach { option ->
                    FilterChip(
                        selected = direction == option,
                        onClick = { onDirectionChange(option) },
                        label = {
                            Text(if (option == TransactionDirection.DEBIT) "Debit" else "Credit")
                        }
                    )
                }
            }
            OutlinedTextField(
                value = merchant,
                onValueChange = onMerchantChange,
                label = { Text("Merchant or sender") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sms-paste-merchant")
            )
            if (reference != null) {
                Text(
                    text = "Reference: $reference",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = maskedMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
