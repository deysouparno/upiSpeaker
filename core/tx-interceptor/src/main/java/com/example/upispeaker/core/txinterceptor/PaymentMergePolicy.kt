package com.example.upispeaker.core.txinterceptor

import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import kotlin.math.abs

/** The minimal facts about a payment that dedupe needs. */
data class IncomingPayment(
    val direction: String,
    val amount: String,
    val timestamp: Long,
    val source: TransactionSource,
    val utrRef: String? = null
)

/**
 * A UPI notification and a bank SMS for the same payment can be an hour apart (the SMS
 * may be imported by hand long after the notification arrived). This is the one window
 * used by every cross-source match.
 */
const val DEDUP_WINDOW_MS: Long = 60L * 60L * 1000L

/**
 * Source-aware merge policy, shared by the notification service and the SMS picker.
 *
 * Pure on purpose: the decision is unit-tested with plain rows, while the DAO supplies the
 * two candidates it needs.
 */
object PaymentMergePolicy {

    enum class Decision {
        /** Nothing similar exists: insert a new row. */
        INSERT,

        /** Upgrade the matched row in place instead of inserting a duplicate. */
        MERGE,

        /** Already handled (even if the row was deleted): do not re-import. */
        SKIP_ALREADY_RECORDED
    }

    /**
     * - A UTR hit on a live row upgrades it.
     * - A UTR hit on a soft-deleted row means "already handled": never resurrect or re-import.
     * - Otherwise only an opposite-source, unmerged row with the same amount inside
     *   ±[DEDUP_WINDOW_MS] merges. Two notifications of the same source never merge here.
     */
    fun decide(
        incoming: IncomingPayment,
        utrMatch: UpiTransaction?,
        windowCandidate: UpiTransaction?
    ): Decision {
        if (utrMatch != null) {
            // A reference from the opposite leg (debit SMS vs credit UPI alert) is not
            // the same payment: never merge across direction.
            if (utrMatch.direction != incoming.direction) return Decision.INSERT
            return if (utrMatch.isDeleted) Decision.SKIP_ALREADY_RECORDED else Decision.MERGE
        }
        if (windowCandidate != null &&
            !windowCandidate.isDeleted &&
            !windowCandidate.isMerged &&
            windowCandidate.source != incoming.source &&
            windowCandidate.direction == incoming.direction &&
            windowCandidate.amount == incoming.amount &&
            abs(windowCandidate.timestamp - incoming.timestamp) <= DEDUP_WINDOW_MS &&
            !hasConflictingReference(incoming.utrRef, windowCandidate)
        ) {
            return Decision.MERGE
        }
        return Decision.INSERT
    }

    /**
     * Same-source duplicate check used by the notification listener.
     *
     * A matching reference means the same payment. Two rows with *different* references
     * are deliberately kept apart even when amount and time collide - two real payments
     * can look identical otherwise. With no reference at all, the short time window stays
     * the only signal and the rows are treated as one.
     */
    fun isSameSourceDuplicate(
        incoming: IncomingPayment,
        existing: UpiTransaction?
    ): Boolean {
        if (existing == null) return false
        if (existing.direction != incoming.direction) return false
        return !hasConflictingReference(incoming.utrRef, existing)
    }

    private fun hasConflictingReference(incomingRef: String?, row: UpiTransaction): Boolean {
        val rowRef = row.upiRefId ?: row.utrRef
        return incomingRef != null && rowRef != null && incomingRef != rowRef
    }

    /**
     * Reverse check for the SMS picker: is this inbox message already in the ledger as a
     * UPI notification? A matching UTR always counts; the amount/time window only while
     * the notification row has not already been merged.
     */
    fun isAlreadyRecorded(incoming: IncomingPayment, existing: List<UpiTransaction>): Boolean =
        existing.any { row ->
            row.source == TransactionSource.UPI_NOTIFICATION &&
                !row.isDeleted &&
                (
                    (incoming.utrRef != null && row.utrRef == incoming.utrRef) ||
                        (!row.isMerged &&
                            row.direction == incoming.direction &&
                            row.amount == incoming.amount &&
                            abs(row.timestamp - incoming.timestamp) <= DEDUP_WINDOW_MS)
                    )
        }
}
