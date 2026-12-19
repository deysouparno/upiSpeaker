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
            return if (utrMatch.isDeleted) Decision.SKIP_ALREADY_RECORDED else Decision.MERGE
        }
        if (windowCandidate != null &&
            !windowCandidate.isDeleted &&
            !windowCandidate.isMerged &&
            windowCandidate.source != incoming.source &&
            windowCandidate.direction == incoming.direction &&
            windowCandidate.amount == incoming.amount &&
            abs(windowCandidate.timestamp - incoming.timestamp) <= DEDUP_WINDOW_MS
        ) {
            return Decision.MERGE
        }
        return Decision.INSERT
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
