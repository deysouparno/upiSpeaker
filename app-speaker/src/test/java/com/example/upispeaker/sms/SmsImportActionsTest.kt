package com.example.upispeaker.sms

import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.UpiCaptureListener
import com.example.upispeaker.core.txinterceptor.UpiCaptureListeners
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsImportActionsTest {

    private class FakeLedger : SmsLedgerGateway {
        var existing: UpiTransaction? = null
        val inserted = mutableListOf<UpiTransaction>()
        var nextId = 100L

        override suspend fun findExisting(
            upiRefId: String?,
            direction: TransactionDirection,
            amount: String,
            timestamp: Long,
            maskedMessage: String
        ): UpiTransaction? = existing

        override suspend fun insert(transaction: UpiTransaction): Long {
            inserted += transaction
            return nextId++
        }
    }

    private class FakeReview : SmsReviewGateway {
        val deleted = mutableListOf<Long>()

        override suspend fun delete(candidateId: Long) {
            deleted += candidateId
        }
    }

    private class FakeRules : SmsRuleGateway {
        val remembered = mutableListOf<String>()

        override suspend fun remember(sender: String) {
            remembered += sender
        }
    }

    private val ledger = FakeLedger()
    private val review = FakeReview()
    private val rules = FakeRules()
    private val actions = SmsReviewActions(ledger, review, rules)

    private fun candidate(id: Long = 7) = SmsReviewEntity(
        id = id,
        sender = "HDFCBK",
        maskedBody = "Rs 500 debited from a/c XXXX",
        suggestedAmount = "500.00",
        suggestedDirection = TransactionDirection.DEBIT.name,
        reason = "MISSING_DIRECTION",
        capturedAt = 1_000L
    )

    @Test
    fun confirm_insertsThePaymentAndDeletesTheReviewRow() = runBlocking {
        val result = actions.confirm(
            candidate = candidate(),
            amountText = "500",
            direction = TransactionDirection.DEBIT,
            rememberSender = false
        )

        assertEquals(SmsImportResult.Added(100L), result)
        assertEquals(listOf(7L), review.deleted)
        assertEquals(1, ledger.inserted.size)
        val row = ledger.inserted.single()
        assertEquals("500.00", row.amount)
        assertEquals("DEBIT", row.direction)
        assertEquals(TransactionSource.SMS_IMPORT, row.source)
        assertEquals("Rs 500 debited from a/c XXXX", row.rawInterceptedText)
        assertEquals(1_000L, row.timestamp)
    }

    @Test
    fun confirm_duplicateReturnsAlreadyAddedAndInsertsNothing() = runBlocking {
        ledger.existing = ledgerCandidate(id = 42L)

        val result = actions.confirm(
            candidate = candidate(),
            amountText = "500.00",
            direction = TransactionDirection.DEBIT,
            rememberSender = false
        )

        assertEquals(SmsImportResult.AlreadyAdded(42L), result)
        assertTrue(ledger.inserted.isEmpty())
        assertEquals(listOf(7L), review.deleted)
    }

    @Test
    fun confirm_invalidAmountKeepsTheCandidate() = runBlocking {
        val result = actions.confirm(
            candidate = candidate(),
            amountText = "1,23,45",
            direction = TransactionDirection.DEBIT,
            rememberSender = false
        )

        assertEquals(SmsImportResult.InvalidAmount, result)
        assertTrue(ledger.inserted.isEmpty())
        assertTrue(review.deleted.isEmpty())
    }

    @Test
    fun confirm_remembersTheSenderOnlyOnExplicitOptIn() = runBlocking {
        actions.confirm(candidate(), "500", TransactionDirection.DEBIT, rememberSender = false)
        assertTrue(rules.remembered.isEmpty())

        actions.confirm(candidate(id = 8), "500", TransactionDirection.DEBIT, rememberSender = true)
        assertEquals(listOf("HDFCBK"), rules.remembered)
    }

    @Test
    fun dismiss_deletesTheCandidateWithoutTouchingTheLedger() = runBlocking {
        actions.dismiss(candidate())

        assertEquals(listOf(7L), review.deleted)
        assertTrue(ledger.inserted.isEmpty())
        assertTrue(rules.remembered.isEmpty())
    }

    @Test
    fun pasteImport_insertsOnce() = runBlocking {
        val paste = SmsPasteActions(ledger)
        val result = paste.add(draft(), now = 2_000L)

        assertEquals(SmsImportResult.Added(100L), result)
        val row = ledger.inserted.single()
        assertEquals("750.50", row.amount)
        assertEquals("CREDIT", row.direction)
        assertEquals(2_000L, row.timestamp)
        assertEquals("SMS paste", row.appName)
    }

    @Test
    fun pasteImport_checksDuplicatesBeforeSaving() = runBlocking {
        ledger.existing = ledgerCandidate(id = 42L)
        val paste = SmsPasteActions(ledger)

        val result = paste.add(draft(), now = 2_000L)

        assertEquals(SmsImportResult.AlreadyAdded(42L), result)
        assertTrue(ledger.inserted.isEmpty())
    }

    @Test
    fun reviewAndPasteImports_neverDispatchToTheAnnouncementListener() = runBlocking {
        var dispatches = 0
        val listener = object : UpiCaptureListener {
            override suspend fun onUpiTransactionCaptured(
                transaction: UpiTransaction,
                isNew: Boolean
            ) {
                dispatches++
            }
        }
        UpiCaptureListeners.register(listener)
        try {
            actions.confirm(candidate(), "500", TransactionDirection.DEBIT, false)
            SmsPasteActions(ledger).add(draft(), now = 2_000L)
        } finally {
            UpiCaptureListeners.unregister(listener)
        }

        assertEquals(0, dispatches)
    }

    private fun ledgerCandidate(id: Long) = UpiTransaction(
        id = id,
        appName = "HDFCBK",
        amount = "500.00",
        rawInterceptedText = "Rs 500 debited from a/c XXXX",
        direction = TransactionDirection.DEBIT.name
    )

    private fun draft() = SmsPasteDraft(
        amount = "750.50",
        direction = TransactionDirection.CREDIT,
        merchantOrVpa = "Shop",
        vpa = null,
        upiRefId = null,
        maskedMessage = "Rs 750.50 credited from Shop"
    )
}
