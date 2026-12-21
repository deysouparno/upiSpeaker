package com.example.upispeaker.sms

import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter

/** Minimal ledger operations the SMS import paths need. */
interface SmsLedgerGateway {
    suspend fun findExisting(
        upiRefId: String?,
        direction: TransactionDirection,
        amount: String,
        timestamp: Long,
        maskedMessage: String
    ): UpiTransaction?

    suspend fun insert(transaction: UpiTransaction): Long
}

interface SmsReviewGateway {
    suspend fun delete(candidateId: Long)
}

interface SmsRuleGateway {
    suspend fun remember(sender: String)
}

/**
 * Confirm/dismiss logic for the review queue.
 *
 * Deliberately independent of the announcement pipeline: there is no announcer
 * dependency here at all, so confirming a review import cannot speak.
 */
class SmsReviewActions(
    private val ledger: SmsLedgerGateway,
    private val review: SmsReviewGateway,
    private val rules: SmsRuleGateway
) {
    suspend fun confirm(
        candidate: SmsReviewEntity,
        amountText: String,
        direction: TransactionDirection,
        rememberSender: Boolean
    ): SmsImportResult {
        val amount = SmsTransactionFilter.normalizeAmount(amountText)
            ?: return SmsImportResult.InvalidAmount

        val existing = ledger.findExisting(
            upiRefId = candidate.upiRefId,
            direction = direction,
            amount = amount,
            timestamp = candidate.capturedAt,
            maskedMessage = candidate.maskedBody
        )
        if (existing != null) {
            review.delete(candidate.id)
            return SmsImportResult.AlreadyAdded(existing.id)
        }

        val id = ledger.insert(candidate.toTransaction(amount, direction))
        review.delete(candidate.id)
        if (rememberSender) rules.remember(candidate.sender)
        return SmsImportResult.Added(id)
    }

    suspend fun dismiss(candidate: SmsReviewEntity) {
        review.delete(candidate.id)
    }
}

/**
 * Paste import. Duplicate check happens before the insert, and the only dependency is
 * the ledger gateway - there is no capture listener or announcer to call.
 */
class SmsPasteActions(private val ledger: SmsLedgerGateway) {
    suspend fun add(
        draft: SmsPasteDraft,
        now: Long = System.currentTimeMillis()
    ): SmsImportResult {
        val existing = ledger.findExisting(
            upiRefId = draft.upiRefId,
            direction = draft.direction,
            amount = draft.amount,
            timestamp = now,
            maskedMessage = draft.maskedMessage
        )
        if (existing != null) return SmsImportResult.AlreadyAdded(existing.id)
        return SmsImportResult.Added(ledger.insert(draft.toTransaction(now)))
    }
}

internal fun SmsReviewEntity.toTransaction(
    amount: String,
    direction: TransactionDirection
): UpiTransaction {
    val isDebit = direction == TransactionDirection.DEBIT
    return UpiTransaction(
        appName = sender,
        amount = amount,
        rawInterceptedText = maskedBody,
        source = TransactionSource.SMS_IMPORT,
        rawText = maskedBody,
        utrRef = upiRefId,
        direction = direction.name,
        merchantName = if (isDebit) merchantOrVpa else null,
        senderName = if (isDebit) null else merchantOrVpa,
        vpa = vpa,
        upiRefId = upiRefId,
        category = TransactionCategory.MONEY_TRANSFER.name,
        categorizationStatus = CategorizationStatus.AI_DONE.name,
        aiEngineUsed = UpiTransaction.AI_ENGINE_SPEAKER,
        timestamp = capturedAt
    )
}

internal fun SmsPasteDraft.toTransaction(timestamp: Long): UpiTransaction {
    val isDebit = direction == TransactionDirection.DEBIT
    return UpiTransaction(
        appName = "SMS paste",
        amount = amount,
        rawInterceptedText = maskedMessage,
        source = TransactionSource.SMS_IMPORT,
        rawText = maskedMessage,
        utrRef = upiRefId,
        direction = direction.name,
        merchantName = if (isDebit) merchantOrVpa else null,
        senderName = if (isDebit) null else merchantOrVpa,
        vpa = vpa,
        upiRefId = upiRefId,
        category = TransactionCategory.MONEY_TRANSFER.name,
        categorizationStatus = CategorizationStatus.AI_DONE.name,
        aiEngineUsed = UpiTransaction.AI_ENGINE_SPEAKER,
        timestamp = timestamp
    )
}
