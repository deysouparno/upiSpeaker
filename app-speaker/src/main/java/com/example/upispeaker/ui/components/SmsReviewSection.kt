package com.example.upispeaker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.ui.theme.LocalExtendedColors

/** Short, human label for a persisted review reason. */
fun reviewReasonLabel(reason: String): String = when (reason) {
    "MULTIPLE_AMOUNTS" -> "Several amounts found"
    "CONFLICTING_DIRECTION" -> "Debit and credit both mentioned"
    "MISSING_DIRECTION" -> "Direction unclear"
    "UNMARKED_AMOUNT" -> "Amount has no currency mark"
    "BALANCE_UNCERTAIN" -> "Balance vs payment unclear"
    "REFUND_UNCERTAIN" -> "Refund or reversal needs context"
    else -> "Needs a quick check"
}

/**
 * Compact unresolved-review list shared by Home and History.
 *
 * Both screens receive the same persisted flow from the ViewModel, so confirming or
 * dismissing here immediately updates the other one too.
 */
@Composable
fun SmsReviewSection(
    candidates: List<SmsReviewEntity>,
    onConfirm: (SmsReviewEntity) -> Unit,
    onDismiss: (SmsReviewEntity) -> Unit,
    onOpenReview: () -> Unit,
    modifier: Modifier = Modifier,
    maxItems: Int = 3
) {
    if (candidates.isEmpty()) return
    val extended = LocalExtendedColors.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Needs review",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.padding(start = 6.dp)
                ) {
                    Text(
                        text = candidates.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenReview) { Text("View all") }
            }

            candidates.take(maxItems).forEach { candidate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = candidate.sender,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = candidate.maskedBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = reviewReasonLabel(candidate.reason),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (candidate.suggestedAmount != null &&
                        candidate.suggestedDirection != null
                    ) {
                        TextButton(onClick = { onConfirm(candidate) }) { Text("Add") }
                    }
                    IconButton(
                        onClick = { onDismiss(candidate) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss review item",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
