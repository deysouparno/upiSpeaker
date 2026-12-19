package com.example.upispeaker.feature.qr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.feature.qr.QrCardTheme
import com.example.upispeaker.feature.qr.QrCodeGenerator
import com.example.upispeaker.feature.qr.QrProfileDraft
import com.example.upispeaker.feature.qr.UpiQrPayload
import com.example.upispeaker.feature.qr.qrMatrixInkArgb
import com.example.upispeaker.feature.qr.data.QrProfileEntity

/**
 * Add / edit sheet for one standee: payee name, UPI ID, a short label, and whether it is
 * the primary QR. Editing also offers delete and "set primary".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
        mutableStateOf(profile?.themeKey ?: QrCardTheme.DEFAULT.key)
    }
    var useBlackQrMatrix by rememberSaveable(profile?.id) {
        mutableStateOf(profile?.useBlackQrMatrix ?: true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (profile == null) "Add UPI QR" else "Edit UPI QR",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            // Live preview: header color, matrix style, name and UPI ID update as you type.
            QrCardPreview(
                theme = QrCardTheme.fromKey(themeKey),
                useBlackQrMatrix = useBlackQrMatrix,
                payeeName = payeeName,
                upiId = upiId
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Card theme",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = QrCardTheme.fromKey(themeKey).displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QrCardTheme.entries.forEach { theme ->
                        val selected = theme.key == themeKey
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(theme.headerColor)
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Keep QR code black",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Best for fast scanning",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = useBlackQrMatrix,
                        onCheckedChange = { useBlackQrMatrix = it }
                    )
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
                    onSave(
                        QrProfileDraft(
                            label = label,
                            upiId = upiId,
                            payeeName = payeeName,
                            isPrimary = makePrimary,
                            themeKey = themeKey,
                            useBlackQrMatrix = useBlackQrMatrix
                        )
                    )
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

/**
 * Live miniature of the standee: themed header, framed QR with the resolved matrix ink, and
 * the payee identity. Uses the typed values so the user sees the real result before saving.
 */
@Composable
private fun QrCardPreview(
    theme: QrCardTheme,
    useBlackQrMatrix: Boolean,
    payeeName: String,
    upiId: String
) {
    val displayName = payeeName.trim().ifBlank { "Your Name" }
    val displayUpi = upiId.trim().ifBlank { "yourname@upi" }
    val payload = UpiQrPayload.build(displayUpi, displayName)
    val ink = qrMatrixInkArgb(theme.key, useBlackQrMatrix)
    val bitmap = remember(payload, ink) { QrCodeGenerator.generate(payload, 512, inkColor = ink) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.headerColor)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "PREVIEW",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "UPI",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White,
                border = BorderStroke(0.75.dp, Color(0xFFE6E4DE))
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "QR preview",
                    modifier = Modifier.padding(8.dp).size(92.dp)
                )
            }
            Text(
                text = displayName,
                color = Color(0xFF111312),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = displayUpi,
                color = Color(0xFF575B58),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
