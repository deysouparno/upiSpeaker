package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection

/**
 * Regex pre-hints for Indian bank/UPI message formats, used both as prompt context
 * and as a fallback when the model returns junk.
 */
object TransactionTextHints {

    // "UPI/DR/D619650915942/PRANAV PR" or "UPI/P2A/123456789012/SOME NAME"
    private val slashUpi = Regex(
        """UPI/(?:DR|CR|P2A|P2M)/([A-Za-z0-9]+)/([^/\n]+)""",
        RegexOption.IGNORE_CASE
    )

    fun extractName(rawText: String, direction: TransactionDirection): String? {
        slashUpi.find(rawText)?.groupValues?.get(2)?.let { candidate ->
            normalizeName(candidate)?.let { return it }
        }
        return if (direction == TransactionDirection.CREDIT) {
            CreditSenderExtractor.extract(rawText)
        } else {
            null
        }
    }

    /**
     * Title-cases a raw name and rejects junk: "PRANAV PR" -> "Pranav Pr",
     * "S" -> null (never a single letter).
     */
    fun normalizeName(raw: String): String? {
        val cleaned = raw
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.', ',', '-', ':', ';', '/')
        if (cleaned.count { it.isLetter() } < 2) return null
        return cleaned.split(' ').joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }
}
