package com.example.upispeaker.feature.qr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.upispeaker.feature.qr.data.QrProfileEntity

/**
 * Payment-specific QR: pick one of the saved UPI IDs, type the amount to request, and the
 * caller opens a full-screen QR for exactly that amount and that UPI ID.
 *
 * The amount is encoded as `&am=` in the UPI payload, so the customer's app opens with the
 * amount pre-filled and locked to the request.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrRequestSheet(
    profiles: List<QrProfileEntity>,
    onDismiss: () -> Unit,
    onShowQr: (QrProfileEntity, String) -> Unit,
    initialProfile: QrProfileEntity? = null,
    initialAmount: String? = null
) {
    var selectedId by rememberSaveable(initialProfile?.id, profiles.size) {
        mutableStateOf(initialProfile?.id ?: profiles.firstOrNull()?.id ?: 0L)
    }
    var amount by rememberSaveable(initialAmount) { mutableStateOf(initialAmount.orEmpty()) }
    val selected = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
    val amountIsValid = (amount.toDoubleOrNull() ?: 0.0) > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Request a payment",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pick the UPI ID that should receive the money, then enter the amount " +
                    "the customer has to pay.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (profiles.isEmpty()) {
                Text(
                    text = "Save a UPI ID first with Add UPI QR.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(profiles, key = { it.id }) { profile ->
                        FilterChip(
                            selected = profile.id == selected?.id,
                            onClick = { selectedId = profile.id },
                            label = { Text(profile.label) }
                        )
                    }
                }
                selected?.let { profile ->
                    Text(
                        text = profile.upiId,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("""\d{0,9}(\.\d{0,2})?"""))) {
                            amount = input
                        }
                    },
                    label = { Text("Amount to request") },
                    prefix = { Text("₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { selected?.let { onShowQr(it, amount) } },
                    enabled = selected != null && amountIsValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Show payment QR")
                }
            }
        }
    }
}
