package com.example.upispeaker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.ui.formatCurrencyCompact
import com.example.upispeaker.ui.theme.LocalExtendedColors
import com.example.upispeaker.ui.theme.tabularFigures
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class BreakdownPeriod(val label: String, val maxBuckets: Int) {
    WEEKLY("Weekly", 8),
    MONTHLY("Monthly", 12),
    QUARTERLY("Quarterly", 8),
    YEARLY("Yearly", 6)
}

internal data class BreakdownBucket(val label: String, val credit: Double, val debit: Double)

/**
 * Groups transactions into the last [BreakdownPeriod.maxBuckets] periods of the selected
 * [period], ending at the current period. Empty periods are kept so the chart has no gaps.
 */
internal fun buildBreakdown(
    transactions: List<UpiTransaction>,
    period: BreakdownPeriod,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): List<BreakdownBucket> {
    if (transactions.isEmpty()) return emptyList()

    val totalsByStart = transactions
        .groupBy { tx ->
            bucketStart(
                Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate(),
                period
            )
        }
        .mapValues { (_, txs) ->
            var credit = 0.0
            var debit = 0.0
            txs.forEach { tx ->
                val value = tx.amount.toDoubleOrNull() ?: 0.0
                if (tx.direction == TransactionDirection.DEBIT.name) debit += value else credit += value
            }
            credit to debit
        }

    val currentStart = bucketStart(today, period)
    val latestStart = maxOf(totalsByStart.keys.maxOrNull() ?: currentStart, currentStart)

    return (0 until period.maxBuckets)
        .map { offset -> shift(latestStart, period, -offset.toLong()) }
        .sorted()
        .map { start ->
            val (credit, debit) = totalsByStart[start] ?: (0.0 to 0.0)
            BreakdownBucket(bucketLabel(start, period), credit, debit)
        }
}

private fun bucketStart(date: LocalDate, period: BreakdownPeriod): LocalDate = when (period) {
    BreakdownPeriod.WEEKLY -> date.minusDays((date.dayOfWeek.value - 1).toLong())
    BreakdownPeriod.MONTHLY -> date.withDayOfMonth(1)
    BreakdownPeriod.QUARTERLY -> LocalDate.of(date.year, ((date.monthValue - 1) / 3) * 3 + 1, 1)
    BreakdownPeriod.YEARLY -> LocalDate.of(date.year, 1, 1)
}

private fun shift(start: LocalDate, period: BreakdownPeriod, periods: Long): LocalDate =
    when (period) {
        BreakdownPeriod.WEEKLY -> start.plusWeeks(periods)
        BreakdownPeriod.MONTHLY -> start.plusMonths(periods)
        BreakdownPeriod.QUARTERLY -> start.plusMonths(periods * 3)
        BreakdownPeriod.YEARLY -> start.plusYears(periods)
    }

private fun bucketLabel(start: LocalDate, period: BreakdownPeriod): String = when (period) {
    BreakdownPeriod.WEEKLY -> start.format(
        DateTimeFormatter.ofPattern(
            "d MMM",
            Locale.getDefault()
        )
    )

    BreakdownPeriod.MONTHLY -> start.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault()))
    BreakdownPeriod.QUARTERLY -> "Q${(start.monthValue - 1) / 3 + 1} ${start.year % 100}"
    BreakdownPeriod.YEARLY -> start.year.toString()
}

@Composable
fun BreakdownCard(transactions: List<UpiTransaction>, modifier: Modifier = Modifier) {
    var period by rememberSaveable { mutableStateOf(BreakdownPeriod.MONTHLY) }
    val buckets = buildBreakdown(transactions, period)
    val extended = LocalExtendedColors.current

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Breakdown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                PeriodDropdown(period = period, onPeriodSelected = { period = it })
            }
            if (buckets.isEmpty()) {
                Text(
                    "No payments yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                BarChart(buckets = buckets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LegendItem(
                        color = extended.creditText,
                        label = "In ${formatCurrencyCompact(buckets.sumOf { it.credit })}"
                    )
                    LegendItem(
                        color = extended.debitText,
                        label = "Out ${formatCurrencyCompact(buckets.sumOf { it.debit })}"
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodDropdown(period: BreakdownPeriod, onPeriodSelected: (BreakdownPeriod) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text("${period.label} ▾", style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BreakdownPeriod.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onPeriodSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun BarChart(buckets: List<BreakdownBucket>, modifier: Modifier = Modifier) {
    val extended = LocalExtendedColors.current
    val peak = buckets.maxOf { maxOf(it.credit, it.debit) }.coerceAtLeast(1.0)

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().height(96.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(4) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            buckets.forEach { bucket ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Bar(
                            value = bucket.credit,
                            peak = peak,
                            color = extended.creditText,
                            modifier = Modifier.weight(1f)
                        )
                        Bar(
                            value = bucket.debit,
                            peak = peak,
                            color = extended.debitText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.tabularFigures(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Bar(value: Double, peak: Double, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height((96.dp * (value / peak).toFloat()).coerceAtLeast(2.dp))
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(color)
    )
}
