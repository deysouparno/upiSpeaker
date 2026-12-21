package com.example.upispeaker.sms

/** What happened when a review candidate or pasted SMS was saved. */
sealed interface SmsImportResult {
    data class Added(val transactionId: Long) : SmsImportResult

    /** The payment is already in the ledger; nothing was inserted. */
    data class AlreadyAdded(val transactionId: Long) : SmsImportResult

    data object InvalidAmount : SmsImportResult
}
