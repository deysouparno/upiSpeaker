package com.example.upispeaker.expense.ui.components

import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BreakdownTest {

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

    private fun List<BreakdownBucket>.bucket(label: String): BreakdownBucket =
        first { it.label == label }

    @Test
    fun emptyTransactions_produceNoBuckets() {
        assertEquals(emptyList<BreakdownBucket>(), buildBreakdown(emptyList(), BreakdownPeriod.MONTHLY, zone = zone))
    }

    @Test
    fun monthly_groupsByMonth_andFillsGaps() {
        val transactions = listOf(
            tx("100.0", LocalDate.of(2026, 10, 5)),
            tx("50.0", LocalDate.of(2026, 10, 20)),
            tx("75.0", LocalDate.of(2026, 12, 1))
        )

        val buckets = buildBreakdown(
            transactions,
            BreakdownPeriod.MONTHLY,
            today = LocalDate.of(2026, 12, 10),
            zone = zone
        )

        assertEquals(12, buckets.size)
        assertEquals(150.0, buckets.bucket("Oct").credit, 0.001)
        assertEquals(0.0, buckets.bucket("Nov").credit, 0.001)
        assertEquals(75.0, buckets.bucket("Dec").credit, 0.001)
    }

    @Test
    fun monthly_separatesCreditsAndDebits() {
        val transactions = listOf(
            tx("100.0", LocalDate.of(2026, 11, 2)),
            tx("40.0", LocalDate.of(2026, 11, 3), TransactionDirection.DEBIT),
            tx("10.0", LocalDate.of(2026, 11, 4), TransactionDirection.DEBIT)
        )

        val buckets = buildBreakdown(
            transactions,
            BreakdownPeriod.MONTHLY,
            today = LocalDate.of(2026, 11, 20),
            zone = zone
        )

        assertEquals(100.0, buckets.bucket("Nov").credit, 0.001)
        assertEquals(50.0, buckets.bucket("Nov").debit, 0.001)
    }

    @Test
    fun weekly_startsOnMonday_andSumsTheWeek() {
        // 2026-11-02 is a Monday
        val transactions = listOf(
            tx("10.0", LocalDate.of(2026, 11, 2)),
            tx("20.0", LocalDate.of(2026, 11, 8)),
            tx("5.0", LocalDate.of(2026, 11, 9))
        )

        val buckets = buildBreakdown(
            transactions,
            BreakdownPeriod.WEEKLY,
            today = LocalDate.of(2026, 11, 15),
            zone = zone
        )

        assertEquals(30.0, buckets.bucket("2 Nov").credit, 0.001)
        assertEquals(5.0, buckets.bucket("9 Nov").credit, 0.001)
    }

    @Test
    fun quarterly_groupsByCalendarQuarter() {
        val transactions = listOf(
            tx("10.0", LocalDate.of(2026, 1, 15)),
            tx("20.0", LocalDate.of(2026, 3, 31)),
            tx("5.0", LocalDate.of(2026, 4, 1))
        )

        val buckets = buildBreakdown(
            transactions,
            BreakdownPeriod.QUARTERLY,
            today = LocalDate.of(2026, 5, 1),
            zone = zone
        )

        assertEquals(30.0, buckets.bucket("Q1 26").credit, 0.001)
        assertEquals(5.0, buckets.bucket("Q2 26").credit, 0.001)
    }

    @Test
    fun yearly_groupsByYear() {
        val transactions = listOf(
            tx("10.0", LocalDate.of(2025, 6, 1)),
            tx("20.0", LocalDate.of(2025, 12, 31)),
            tx("5.0", LocalDate.of(2026, 1, 1))
        )

        val buckets = buildBreakdown(
            transactions,
            BreakdownPeriod.YEARLY,
            today = LocalDate.of(2026, 2, 1),
            zone = zone
        )

        assertEquals(30.0, buckets.bucket("2025").credit, 0.001)
        assertEquals(5.0, buckets.bucket("2026").credit, 0.001)
    }
}
