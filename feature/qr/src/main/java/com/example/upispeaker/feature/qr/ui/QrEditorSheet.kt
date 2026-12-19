package com.example.upispeaker.feature.qr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.upispeaker.feature.qr.QrCardTheme
import com.example.upispeaker.feature.qr.QrProfileDraft
import com.example.upispeaker.feature.qr.data.QrProfileEntity

/**
 * Add / edit sheet for one standee: payee name, UPI ID, a short label, and whether it is
 * the primary QR. Editing also offers delete and "set primary".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrEditorSheet(
    profile: QrProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (QrProfileDraft) -> Unit,
    onDelete: (QrProfileEntity) -> Unit,
    onSetPrimary: (QrProfileEntity) -> Unit
) {
    var payeeName by rememberSaveable(profile?.id) { mutableStateOf(profile?.payeeName.orEmpty()) }
    var upiId by rememberSaveable(profile?.id) { mutableStateOf(profile?.upiId.orEmpty()) }
    var label by rememberSaveable(profile?.id) { mutableStateOf(profile?.label.orEmpty()) }
    var makePrimary by rememberSaveable(profile?.id) { mutableStateOf(profile?.isPrimary ?: true) }
    var themeKey by rememberSaveable(profile?.id) {
        mutableStateOf(profile?.themeKey ?: QrCardTheme.PINE.key)
    }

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
                text = if (profile == null) "Add UPI QR" else "Edit UPI QR",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = payeeName,
                onValueChange = { payeeName = it },
                label = { Text("Payee name") },
                placeholder = { Text("Shown under the QR") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = upiId,
                onValueChange = { upiId = it },
                label = { Text("UPI ID") },
                placeholder = { Text("shop@okhdfcbank") },
                supportingText = { Text("The ID that receives the money") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label (optional)") },
                placeholder = { Text("Counter, Cash, Delivery…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Card theme",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QrCardTheme.entries.forEach { theme ->
                        val selected = theme.key == themeKey
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(theme.color)
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { themeKey = theme.key },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = theme.displayName,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Primary QR", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Opened first in the carousel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = makePrimary, onCheckedChange = { makePrimary = it })
            }
            Button(
                onClick = {
                    onSave(QrProfileDraft(label, upiId, payeeName, makePrimary, themeKey))
                },
                enabled = upiId.contains('@') && payeeName.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Save QR")
            }
            if (profile != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!profile.isPrimary) {
                        OutlinedButton(
                            onClick = { onSetPrimary(profile) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Set primary")
                        }
                    }
                    OutlinedButton(
                        onClick = { onDelete(profile) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
