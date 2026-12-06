package com.example.upispeaker

import com.example.upispeaker.data.TransactionDirection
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

    private val debitKeywords = listOf("debited", "deducted", "spent", "paid", "sent", "transferred")
    private val creditKeywords = listOf("credited", "received", "deposited")
    private val keywordRegexes = (debitKeywords + creditKeywords)
        .associateWith { Regex("""\b${Regex.escape(it)}\b""") }

    private val blockedTerms = listOf("otp", "one time password", "failed", "declined")
    private val railTerms = listOf("upi", "vpa", "@", "ref no", "refno", "utr")

    fun parse(text: String): ParsedSmsTransaction? {
        val message = text.trim()
        if (message.isEmpty()) return null

        val lower = message.lowercase(Locale.ROOT)
        if (blockedTerms.any { lower.contains(it) }) return null
        if (railTerms.none { lower.contains(it) }) return null

        val direction = detectDirection(message) ?: return null
        val amount = extractAmount(message) ?: return null

        val maskedMessage = maskAccountNumbers(message)
        val vpa = vpaRegex.find(maskedMessage)?.value
        val upiRefId = extractUpiRefId(maskedMessage)
        val merchantOrVpa = extractMerchant(maskedMessage, direction, vpa)

        return ParsedSmsTransaction(
            amount = amount,
            direction = direction,
            upiRefId = upiRefId,
            merchantOrVpa = merchantOrVpa,
            vpa = vpa,
            maskedMessage = maskedMessage
        )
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

    private fun firstKeywordIndex(text: String, words: List<String>): Int? =
        words.mapNotNull { word -> keywordRegexes[word]?.find(text)?.range?.first }.minOrNull()

    private fun extractMerchant(
        text: String,
        direction: TransactionDirection,
        vpa: String?
    ): String? {
        if (vpa != null) return vpa

        val anchors = if (direction == TransactionDirection.CREDIT) listOf("from", "to")
        else listOf("trf to", "to")

        for (anchor in anchors) {
            val match = Regex("""(?i)\b${Regex.escape(anchor)}\s+([A-Za-z0-9][A-Za-z0-9 ._&-]{2,40})""")
                .find(text) ?: continue
            val candidate = match.groupValues[1]
                .split(Regex("""(?i)\s+(?:on|via|using|ref|upi)\b"""))
                .first()
                .replaceFirst(Regex("""(?i)^vpa\s+"""), "")
                .trim()
                .trimEnd('.', ',', '-')
            if (candidate.isNotBlank()) return candidate
        }
        return null
    }
}
