package com.example.upispeaker.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.ui.components.SegmentedFilter
import com.example.upispeaker.core.ui.formatCurrency
import com.example.upispeaker.core.ui.theme.tabularFigures
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class CollectionPeriod(val label: String, val bucketCount: Int) {
    DAILY("Daily", 7),
    WEEKLY("Weekly", 8),
    MONTHLY("Monthly", 6),
    YEARLY("Yearly", 5)
}

internal data class CollectionBucket(val label: String, val amount: Double)

internal data class CollectionStats(
    val buckets: List<CollectionBucket>,
    val total: Double,
    val paymentCount: Int
) {
    val average: Double get() = if (paymentCount == 0) 0.0 else total / paymentCount
}

/**
 * Incoming collections only, grouped into the last [CollectionPeriod.bucketCount] buckets
 * of [period] ending at the current one.
 *
 * Debits are deliberately ignored: this chart answers "how much did I collect?".
 */
internal fun buildCollectionStats(
    transactions: List<UpiTransaction>,
    period: CollectionPeriod,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): CollectionStats {
    val currentStart = bucketStart(today, period)
    val windowStart = shift(currentStart, period, -(period.bucketCount - 1L))

    val creditsInWindow = transactions.filter {
        it.direction == TransactionDirection.CREDIT.name &&
            bucketStart(Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate(), period)
                .let { start -> start >= windowStart && start <= currentStart }
    }

    val totals = creditsInWindow
        .groupBy {
            bucketStart(Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate(), period)
        }
        .mapValues { (_, rows) -> rows.sumOf { it.amount.toDoubleOrNull() ?: 0.0 } }

    val buckets = (period.bucketCount - 1 downTo 0).map { offset ->
        val start = shift(currentStart, period, -offset.toLong())
        CollectionBucket(label(start, period), totals[start] ?: 0.0)
    }
    return CollectionStats(
        buckets = buckets,
        total = buckets.sumOf { it.amount },
        paymentCount = creditsInWindow.size
    )
}

private fun bucketStart(date: LocalDate, period: CollectionPeriod): LocalDate = when (period) {
    CollectionPeriod.DAILY -> date
    CollectionPeriod.WEEKLY -> date.minusDays((date.dayOfWeek.value - 1).toLong())
    CollectionPeriod.MONTHLY -> date.withDayOfMonth(1)
    CollectionPeriod.YEARLY -> LocalDate.of(date.year, 1, 1)
}

private fun shift(start: LocalDate, period: CollectionPeriod, buckets: Long): LocalDate =
    when (period) {
        CollectionPeriod.DAILY -> start.plusDays(buckets)
        CollectionPeriod.WEEKLY -> start.plusWeeks(buckets)
        CollectionPeriod.MONTHLY -> start.plusMonths(buckets)
        CollectionPeriod.YEARLY -> start.plusYears(buckets)
    }

private fun label(start: LocalDate, period: CollectionPeriod): String = when (period) {
    CollectionPeriod.DAILY ->
        start.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))

    CollectionPeriod.WEEKLY ->
        start.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

    CollectionPeriod.MONTHLY ->
        start.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault()))

    CollectionPeriod.YEARLY -> start.year.toString()
}

/** Dedicated stats page: period toggle, incoming-only chart and the period totals. */
@Composable
fun CollectionStatsScreen(
    transactions: List<UpiTransaction>,
    onBack: () -> Unit,
    yearMonth: YearMonth? = null
) {
    var periodName by rememberSaveable { mutableStateOf(CollectionPeriod.MONTHLY.name) }
    val period = CollectionPeriod.valueOf(periodName)
    // Anchor the buckets at today for the current month, and at the month end otherwise.
    val anchorDate = remember(yearMonth) {
        when {
            yearMonth == null || yearMonth == YearMonth.now() -> LocalDate.now()
            else -> yearMonth.atEndOfMonth()
        }
    }
    val stats = remember(transactions, period, anchorDate) {
        buildCollectionStats(transactions, period, today = anchorDate)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
            Column {
                Text(
                    text = "Collection Stats",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buildString {
                        append("Incoming payments only")
                        yearMonth?.let {
                            append(" · ")
                            append(it.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SegmentedFilter(
                options = CollectionPeriod.entries.map { it.label },
                selectedIndex = period.ordinal,
                onSelect = { periodName = CollectionPeriod.entries[it].name },
                modifier = Modifier.fillMaxWidth()
            )
            CollectionBarChart(
                buckets = stats.buckets,
                barColor = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStat(
                    label = "Total collected",
                    value = formatCurrency(stats.total),
                    modifier = Modifier.weight(1.3f)
                )
                SummaryStat(
                    label = "Payments",
                    value = stats.paymentCount.toString(),
                    modifier = Modifier.weight(0.8f)
                )
                SummaryStat(
                    label = "Average",
                    value = formatCurrency(stats.average),
                    modifier = Modifier.weight(1.1f)
                )
            }
        }
    }
}

@Composable
private fun CollectionBarChart(buckets: List<CollectionBucket>, barColor: Color) {
    val peak = buckets.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        buckets.forEach { bucket ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val fraction by animateFloatAsState(
                        targetValue = (bucket.amount / peak).toFloat().coerceIn(0f, 1f),
                        animationSpec = tween(400),
                        label = "collectionBar"
                    )
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(barColor)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = bucket.label,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabularFigures(),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
