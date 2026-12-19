package com.example.upispeaker.expense.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.ui.formatCurrencyCompact
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Breakdown",
                    style = MaterialTheme.typography.titleMedium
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
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
        ) {
            Text(
                "${period.label} ▾",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Box(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            val dashed = PathEffect.dashPathEffect(
                intervals = floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                phase = 0f
            )
            repeat(4) { index ->
                val y = size.height * index / 3f
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 0.75.dp.toPx(),
                    pathEffect = dashed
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
                        modifier = Modifier.height(96.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Bar(
                            value = bucket.credit,
                            peak = peak,
                            color = extended.creditText
                        )
                        Bar(
                            value = bucket.debit,
                            peak = peak,
                            color = extended.debitText
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        color = extended.textMuted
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
private fun Bar(value: Double, peak: Double, color: Color) {
    val target = if (value <= 0.0) 0f else (value / peak).toFloat().coerceIn(0f, 1f)
    val animatedFraction = remember { Animatable(0f) }
    LaunchedEffect(target) {
        animatedFraction.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing)
        )
    }
    val minimumHeight = if (target > 0f) 2.dp else 0.dp

    Box(
        modifier = Modifier
            .width(6.dp)
            .height((96.dp * animatedFraction.value).coerceAtLeast(minimumHeight))
            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
            .background(color)
    )
}
