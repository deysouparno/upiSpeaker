package com.example.upispeaker.sms

import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.txinterceptor.parsing.SmsClassification
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter

/** A user-checked SMS payment, ready to be written to the ledger. */
data class SmsPasteDraft(
    val amount: String,
    val direction: TransactionDirection,
    val merchantOrVpa: String?,
    val vpa: String?,
    val upiRefId: String?,
    /** Masked at parse time; the raw pasted body is never stored. */
    val maskedMessage: String
)

/**
 * Pure state machine behind [com.example.upispeaker.ui.screens.SmsPasteScreen].
 *
 * Parsing only happens when [parse] is called, i.e. after an explicit user action. The
 * clipboard is never read here (or anywhere in the screen), and a paste import is written
 * through the ledger DAO - never through the capture listener - so it cannot speak.
 */
data class SmsPasteState(
    val input: String = "",
    val amount: String = "",
    val direction: TransactionDirection? = null,
    val merchantOrVpa: String? = null,
    val vpa: String? = null,
    val upiRefId: String? = null,
    val maskedMessage: String = "",
    val statusMessage: String? = null,
    val parsed: Boolean = false
) {
    fun editInput(value: String): SmsPasteState = copy(input = value, statusMessage = null)

    /** Runs the strict parser and pre-fills the editable preview. */
    fun parse(): SmsPasteState {
        val text = input.trim()
        if (text.isEmpty()) {
            return copy(statusMessage = "Paste an SMS first.", parsed = false)
        }
        return when (val result = SmsTransactionFilter.classify(text)) {
            is SmsClassification.AutoAdd -> {
                val parsed = result.transaction
                copy(
                    amount = parsed.amount,
                    direction = parsed.direction,
                    merchantOrVpa = parsed.merchantOrVpa,
                    vpa = parsed.vpa,
                    upiRefId = parsed.upiRefId,
                    maskedMessage = parsed.maskedMessage,
                    statusMessage = "Parsed. Check the details, then add the payment.",
                    parsed = true
                )
            }

            is SmsClassification.NeedsReview -> {
                val candidate = result.candidate
                copy(
                    amount = candidate.amount.orEmpty(),
                    direction = candidate.direction,
                    merchantOrVpa = candidate.merchantOrVpa,
                    vpa = candidate.vpa,
                    upiRefId = candidate.upiRefId,
                    maskedMessage = candidate.maskedMessage,
                    statusMessage = "Needs a quick check: choose the amount and direction.",
                    parsed = true
                )
            }

            SmsClassification.Ignored -> copy(
                amount = "",
                direction = null,
                merchantOrVpa = null,
                vpa = null,
                upiRefId = null,
                maskedMessage = "",
                statusMessage = "This doesn't look like a payment SMS.",
                parsed = false
            )
        }
    }

    fun editAmount(value: String): SmsPasteState =
        copy(amount = value.filter { it.isDigit() || it == '.' || it == ',' }, statusMessage = null)

    fun editDirection(value: TransactionDirection): SmsPasteState =
        copy(direction = value, statusMessage = null)

    fun editMerchant(value: String): SmsPasteState =
        copy(merchantOrVpa = value.ifBlank { null }, statusMessage = null)

    /** Returns the confirmed draft, or null when the preview is still incomplete. */
    fun confirm(): SmsPasteDraft? {
        val normalized = SmsTransactionFilter.normalizeAmount(amount) ?: return null
        val direction = direction ?: return null
        if (maskedMessage.isBlank()) return null
        return SmsPasteDraft(
            amount = normalized,
            direction = direction,
            merchantOrVpa = merchantOrVpa?.trim()?.ifBlank { null },
            vpa = vpa,
            upiRefId = upiRefId,
            maskedMessage = maskedMessage
        )
    }

    fun cancel(): SmsPasteState = SmsPasteState()
}
