package com.example.upispeaker.core.txinterceptor

import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentMergePolicyTest {

    private fun row(
        amount: String = "500.00",
        timestamp: Long = 1_000_000L,
        source: TransactionSource = TransactionSource.SMS_IMPORT,
        direction: String = "CREDIT",
        utrRef: String? = null,
        isMerged: Boolean = false,
        isDeleted: Boolean = false
    ) = UpiTransaction(
        id = 1,
        appName = "Test",
        amount = amount,
        rawInterceptedText = "raw",
        direction = direction,
        source = source,
        utrRef = utrRef,
        isMerged = isMerged,
        isDeleted = isDeleted,
        timestamp = timestamp
    )

    private fun incoming(
        amount: String = "500.00",
        timestamp: Long = 1_000_000L,
        source: TransactionSource = TransactionSource.UPI_NOTIFICATION,
        utrRef: String? = null
    ) = IncomingPayment(
        direction = "CREDIT",
        amount = amount,
        timestamp = timestamp,
        source = source,
        utrRef = utrRef
    )

    @Test
    fun exactUtrMatch_merges() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(utrRef = "123456789012"),
            utrMatch = row(utrRef = "123456789012", source = TransactionSource.UPI_NOTIFICATION),
            windowCandidate = null
        )

        assertEquals(PaymentMergePolicy.Decision.MERGE, decision)
    }

    @Test
    fun dedupWindowIsOneHour() {
        assertEquals(3_600_000L, DEDUP_WINDOW_MS)
    }

    @Test
    fun oppositeSourceWithinOneHour_merges() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(timestamp = 1_000_000L),
            utrMatch = null,
            windowCandidate = row(
                timestamp = 1_000_000L + 59 * 60_000L,
                source = TransactionSource.SMS_IMPORT
            )
        )

        assertEquals(PaymentMergePolicy.Decision.MERGE, decision)
    }

    @Test
    fun oppositeSourceAtExactlyOneHour_stillMerges() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(timestamp = 1_000_000L),
            utrMatch = null,
            windowCandidate = row(
                timestamp = 1_000_000L + DEDUP_WINDOW_MS,
                source = TransactionSource.SMS_IMPORT
            )
        )

        assertEquals(PaymentMergePolicy.Decision.MERGE, decision)
    }

    @Test
    fun oppositeSourceOutsideOneHour_doesNotMerge() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(timestamp = 1_000_000L),
            utrMatch = null,
            windowCandidate = row(
                timestamp = 1_000_000L + 61 * 60_000L,
                source = TransactionSource.SMS_IMPORT
            )
        )

        assertEquals(PaymentMergePolicy.Decision.INSERT, decision)
    }

    @Test
    fun twoBackToBackSameAmountNotifications_doNotMerge() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(source = TransactionSource.UPI_NOTIFICATION),
            utrMatch = null,
            windowCandidate = row(source = TransactionSource.UPI_NOTIFICATION)
        )

        assertEquals(PaymentMergePolicy.Decision.INSERT, decision)
    }

    @Test
    fun utrMatchOfTheOppositeDirection_doesNotMerge() {
        val decision = PaymentMergePolicy.decide(
            incoming = IncomingPayment(
                direction = "CREDIT",
                amount = "500.00",
                timestamp = 1_000_000L,
                source = TransactionSource.UPI_NOTIFICATION,
                utrRef = "123456789012"
            ),
            utrMatch = row(
                direction = "DEBIT",
                source = TransactionSource.UPI_NOTIFICATION,
                utrRef = "123456789012"
            ),
            windowCandidate = null
        )

        assertEquals(PaymentMergePolicy.Decision.INSERT, decision)
    }

    @Test
    fun sameAmountButDifferentReferences_doNotMergeAcrossSources() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(timestamp = 1_000_000L, utrRef = "111111111111"),
            utrMatch = null,
            windowCandidate = row(
                timestamp = 1_000_000L,
                source = TransactionSource.SMS_IMPORT,
                utrRef = "222222222222"
            )
        )

        assertEquals(PaymentMergePolicy.Decision.INSERT, decision)
    }

    @Test
    fun sameAmountAndSameReference_mergeAcrossSources() {
        val decision = PaymentMergePolicy.decide(
            incoming = incoming(timestamp = 1_000_000L, utrRef = "111111111111"),
            utrMatch = null,
            windowCandidate = row(
                timestamp = 1_000_000L,
                source = TransactionSource.SMS_IMPORT,
                utrRef = "111111111111"
            )
        )

        assertEquals(PaymentMergePolicy.Decision.MERGE, decision)
    }

    @Test
    fun sameSourceDistinctReferences_areNotDuplicates() {
        assertFalse(
            PaymentMergePolicy.isSameSourceDuplicate(
                incoming(utrRef = "111111111111"),
                row(utrRef = "222222222222")
            )
        )
    }

    @Test
    fun sameSourceSameReference_isDuplicate() {
        assertTrue(
            PaymentMergePolicy.isSameSourceDuplicate(
                incoming(utrRef = "111111111111"),
                row(utrRef = "111111111111")
            )
        )
    }

    @Test
    fun sameSourceWithoutReferences_fallsBackToTheShortWindow() {
        assertTrue(
            PaymentMergePolicy.isSameSourceDuplicate(
                incoming(utrRef = null),
                row(utrRef = null)
            )
        )
    }

    @Test
    fun softDeletedUtrMatch_staysDeletedAndBlocksReimport() {        val decision = PaymentMergePolicy.decide(
            incoming = incoming(utrRef = "123456789012"),
            utrMatch = row(utrRef = "123456789012", isDeleted = true),
            windowCandidate = null
        )

        assertEquals(PaymentMergePolicy.Decision.SKIP_ALREADY_RECORDED, decision)
    }

    @Test
    fun pickerFlagsAMatchingUpiNotification() {
        val existing = listOf(row(source = TransactionSource.UPI_NOTIFICATION))

        assertTrue(
            PaymentMergePolicy.isAlreadyRecorded(
                incoming(source = TransactionSource.SMS_IMPORT),
                existing
            )
        )
    }

    @Test
    fun pickerIgnoresAMergedWindowButStillHonoursTheUtr() {
        val merged = row(source = TransactionSource.UPI_NOTIFICATION, isMerged = true)

        assertFalse(
            PaymentMergePolicy.isAlreadyRecorded(
                incoming(source = TransactionSource.SMS_IMPORT),
                listOf(merged)
            )
        )
        assertTrue(
            PaymentMergePolicy.isAlreadyRecorded(
                incoming(source = TransactionSource.SMS_IMPORT, utrRef = "123456789012"),
                listOf(merged.copy(utrRef = "123456789012"))
            )
        )
    }
}
