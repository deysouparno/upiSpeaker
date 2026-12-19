package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection
import java.util.Locale

data class ParsedSmsTransaction(
    val amount: String,
    val direction: TransactionDirection,
    val upiRefId: String?,
    val merchantOrVpa: String?,
    val vpa: String?,
    val maskedMessage: String
)

/**
 * Fast, private, on-device pre-filter for bank SMS notifications.
 *
 * It rejects OTPs, failed/declined transactions and non-transactional messages,
 * extracts amount/direction/UPI ref/merchant and masks account numbers before
 * anything is stored or sent to an AI model.
 */
object SmsTransactionFilter {

    private val amountRegex = Regex("""(?i)(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.\d{1,2})?)""")
    private val vpaRegex = Regex("""\b[A-Za-z0-9][A-Za-z0-9._-]{1,}@[A-Za-z][A-Za-z0-9]{1,}\b""")
    private val accountRegex = Regex("""(?i)\b(a/?c|account|acct)(?:\s*(?:no\.?|number))?\s*[:#]?\s*[xX*]*\d{2,}""")
    private val refRegexes = listOf(
        Regex("""(?i)\bupi\s*(?:ref(?:erence)?\.?\s*(?:no\.?|number)?|:)\s*[:#-]?\s*(\d{10,16})"""),
        Regex("""(?i)\b(?:ref\s*(?:no\.?)?|rrn|utr\s*(?:no\.?)?)\s*[:#-]?\s*(\d{10,16})"""),
        Regex("""\b(\d{12})\b""")
    )

    private val debitKeywords = listOf(
        "debited", "deducted", "spent", "paid", "sent", "transferred",
        // Credit-card spend phrasing carries no "debited"/"spent": HDFC sends
        // "A transaction of Rs. X was made using your ... Credit Card at <merchant>".
        "was made", "made using"
    )
    private val creditKeywords = listOf("credited", "received", "deposited")
    private val keywordRegexes = (debitKeywords + creditKeywords)
        .associateWith { Regex("""\b${Regex.escape(it)}\b""", RegexOption.IGNORE_CASE) }

    private val blockedTerms = listOf("otp", "one time password", "failed", "declined")

    /** A transaction verb must sit near the amount, which is what separates a real alert
     *  from an offer that merely mentions a price. */
    private val transactionVerbProximity = 40

    fun parse(text: String): ParsedSmsTransaction? {
        val message = text.trim()
        if (message.isEmpty()) return null

        val lower = message.lowercase(Locale.ROOT)
        if (blockedTerms.any { lower.contains(it) }) return null

        val direction = detectDirection(message) ?: return null
        val amount = extractAmount(message) ?: return null
        // Card spends ("Rs 111 spent on ...") carry no UPI/VPA/ref marker at all, so the
        // old rail-term gate silently dropped them. Require proximity to a transaction
        // verb instead, which still rejects price-only promotional messages.
        if (!amountNearTransactionVerb(message)) return null

        return assemble(maskAccountNumbers(message), direction, amount)
    }

    /**
     * Best-effort extraction for the SMS picker's "all messages" mode, where the user
     * explicitly vouches for a message the strict filter rejected (a bank inventing new
     * wording should never make a payment unimportable).
     *
     * Skips the OTP/failed and verb-proximity gates but still requires a readable amount,
     * so this can never produce a zero-value transaction. Direction defaults to DEBIT when
     * the text carries no verb at all.
     */
    fun parseLenient(text: String): ParsedSmsTransaction? {
        val message = text.trim()
        if (message.isEmpty()) return null
        val maskedMessage = maskAccountNumbers(message)
        val amount = extractAmount(maskedMessage) ?: return null
        val direction = detectDirection(maskedMessage) ?: TransactionDirection.DEBIT
        return assemble(maskedMessage, direction, amount)
    }

    private fun assemble(
        maskedMessage: String,
        direction: TransactionDirection,
        amount: String
    ): ParsedSmsTransaction {
        val vpa = vpaRegex.find(maskedMessage)?.value
        return ParsedSmsTransaction(
            amount = amount,
            direction = direction,
            upiRefId = extractUpiRefId(maskedMessage),
            merchantOrVpa = extractMerchant(maskedMessage, direction, vpa),
            vpa = vpa,
            maskedMessage = maskedMessage
        )
    }

    private fun amountNearTransactionVerb(message: String): Boolean {
        val amountMatch = amountRegex.find(message) ?: return false
        val amountStart = amountMatch.range.first
        val amountEnd = amountMatch.range.last
        return (debitKeywords + creditKeywords).any { keyword ->
            keywordRegexes.getValue(keyword).findAll(message).any { match ->
                match.range.first <= amountEnd + transactionVerbProximity &&
                    match.range.last >= amountStart - transactionVerbProximity
            }
        }
    }

    fun detectDirection(text: String): TransactionDirection? {
        val lower = text.lowercase(Locale.ROOT)
        val debitIndex = firstKeywordIndex(lower, debitKeywords)
        val creditIndex = firstKeywordIndex(lower, creditKeywords)
        return when {
            debitIndex == null && creditIndex == null -> null
            debitIndex == null -> TransactionDirection.CREDIT
            creditIndex == null -> TransactionDirection.DEBIT
            debitIndex <= creditIndex -> TransactionDirection.DEBIT
            else -> TransactionDirection.CREDIT
        }
    }

    fun extractAmount(text: String): String? =
        amountRegex.find(text)?.groupValues?.get(1)?.let(::normalizeAmount)

    fun normalizeAmount(raw: String): String? {
        val value = raw.replace(",", "").toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return String.format(Locale.US, "%.2f", value)
    }

    fun maskAccountNumbers(text: String): String =
        accountRegex.replace(text) { match -> "${match.groupValues[1]} XXXX" }

    fun extractUpiRefId(text: String): String? =
        refRegexes.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }

    /** The 12-digit UPI reference (UTR) when the message carries one. */
    fun extractUtr(text: String): String? =
        extractUpiRefId(text)?.takeIf { it.length == 12 }

    private fun firstKeywordIndex(text: String, words: List<String>): Int? =
        words.mapNotNull { word -> keywordRegexes[word]?.find(text)?.range?.first }.minOrNull()

    private fun extractMerchant(
        text: String,
        direction: TransactionDirection,
        vpa: String?
    ): String? {
        if (vpa != null) return vpa

        val anchors = if (direction == TransactionDirection.CREDIT) {
            listOf("from", "to")
        } else {
            listOf("spent on", "spent at", "paid to", "paid at", "debited to", "trf to", "to")
        }

        for (anchor in anchors) {
            val match = Regex("""(?i)\b${Regex.escape(anchor)}\s+([A-Za-z0-9][A-Za-z0-9 ._&-]{2,40})""")
                .find(text) ?: continue
            val candidate = match.groupValues[1]
                .split(Regex("""(?i)\s+(?:on|via|using|ref|upi)\b"""))
                .first()
                .replaceFirst(Regex("""(?i)^vpa\s+"""), "")
                .trim()
                .trimEnd('.', ',', '-')
            // "to 7669709898" is a bank helpline, not a merchant.
            if (candidate.isNotBlank() && candidate.any { it.isLetter() }) return candidate
        }
        return null
    }
}
