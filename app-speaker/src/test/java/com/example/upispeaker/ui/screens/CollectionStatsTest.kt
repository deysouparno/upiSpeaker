package com.example.upispeaker.ui.screens

import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CollectionStatsTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun tx(
        amount: String,
        date: LocalDate,
        direction: TransactionDirection = TransactionDirection.CREDIT
    ) = UpiTransaction(
        appName = "Test",
        amount = amount,
        rawInterceptedText = "$amount-$date",
        direction = direction.name,
        timestamp = date.atStartOfDay(zone).toInstant().toEpochMilli()
    )

    @Test
    fun monthlyBuckets_countOnlyIncomingPayments() {
        val stats = buildCollectionStats(
            transactions = listOf(
                tx("100.0", LocalDate.of(2026, 11, 5)),
                tx("40.0", LocalDate.of(2026, 11, 6), TransactionDirection.DEBIT),
                tx("50.0", LocalDate.of(2026, 12, 1))
            ),
            period = CollectionPeriod.MONTHLY,
            today = LocalDate.of(2026, 12, 10),
            zone = zone
        )

        assertEquals(6, stats.buckets.size)
        assertEquals(100.0, stats.buckets.first { it.label == "Nov" }.amount, 0.001)
        assertEquals(50.0, stats.buckets.first { it.label == "Dec" }.amount, 0.001)
        assertEquals(150.0, stats.total, 0.001)
        assertEquals(2, stats.paymentCount)
        assertEquals(75.0, stats.average, 0.001)
    }

    @Test
    fun dailyWindow_alwaysHasSevenBuckets() {
        val stats = buildCollectionStats(
            transactions = emptyList(),
            period = CollectionPeriod.DAILY,
            today = LocalDate.of(2026, 12, 10),
            zone = zone
        )

        assertEquals(7, stats.buckets.size)
        assertEquals(0, stats.paymentCount)
        assertEquals(0.0, stats.average, 0.001)
    }

    @Test
    fun transactionsOutsideTheWindow_areIgnored() {
        val stats = buildCollectionStats(
            transactions = listOf(tx("999.0", LocalDate.of(2020, 1, 1))),
            period = CollectionPeriod.MONTHLY,
            today = LocalDate.of(2026, 12, 10),
            zone = zone
        )

        assertEquals(0.0, stats.total, 0.001)
        assertEquals(0, stats.paymentCount)
    }

    @Test
    fun weeklyBuckets_startOnMonday() {
        val stats = buildCollectionStats(
            transactions = listOf(tx("10.0", LocalDate.of(2026, 11, 8))),
            period = CollectionPeriod.WEEKLY,
            today = LocalDate.of(2026, 11, 15),
            zone = zone
        )

        // 2026-11-08 is a Sunday, so it belongs to the week starting 2026-11-02.
        assertEquals(10.0, stats.buckets[stats.buckets.size - 2].amount, 0.001)
    }
}
