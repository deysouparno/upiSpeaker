package com.example.upispeaker.core.txinterceptor.parsing

import java.util.Locale

/**
 * Extracts the sender's name or mobile number from UPI credit notifications.
 *
 * Credit notifications are free-form text, so this tries app-specific patterns first,
 * then a generic "from X" pattern, then falls back to a 10-digit Indian mobile number.
 */
object CreditSenderExtractor {

    private const val SENDER = """([A-Za-z0-9][A-Za-z0-9 ._']{1,40}?)"""
    private const val STOP = """(?=\s*(?:₹|rs\.?|inr|\bon\b|\bvia\b|\bon \w|\bin your bank\b|[.,]|$))"""

    private val noiseSuffixes = listOf(
        " on phonepe", " on google pay", " on paytm", " on cred", " via upi",
        " in your bank", " using upi", " on upi"
    )

    private val namePatterns = listOf(
        // "Rahul Sharma paid you ₹500"
        Regex("""(?i)$SENDER\s+paid you"""),
        // "Received ₹500 from Rahul Sharma"
        Regex("""(?i)received\s+(?:rs\.?|inr|₹)?\s*[0-9.,]+\s+from\s+$SENDER$STOP"""),
        // "Money received from Rahul Sharma"
        Regex("""(?i)money received from\s+$SENDER$STOP"""),
        // "You received ₹500 from Rahul Sharma"
        Regex("""(?i)you received\s+(?:rs\.?|inr|₹)?\s*[0-9.,]+\s+from\s+$SENDER$STOP"""),
        // "Rs.500 received from Rahul Sharma"
        Regex("""(?i)(?:rs\.?|inr|₹)\s*[0-9.,]+\s+received from\s+$SENDER$STOP""")
    )

    private val phonePattern = Regex("""(?:\+91[\s-]?)?[6-9](?:[\s-]?\d){9}\b""")

    fun extract(message: String): String? {
        val text = message.trim()
        if (text.isEmpty()) return null

        namePatterns.forEach { pattern ->
            val match = pattern.find(text) ?: return@forEach
            val name = clean(match.groupValues[1]) ?: return@forEach
            // A digit-only capture is either an amount fragment ("50 paid you")
            // or a bare phone number: format real phones, reject the rest.
            if (name.all { it.isDigit() || it.isWhitespace() || it == '-' || it == '+' }) {
                if (name.count { it.isDigit() } >= 10) return formatPhone(name)
                return@forEach
            }
            return name
        }

        return phonePattern.find(text)?.value?.let(::formatPhone)
    }

    private fun clean(raw: String): String? {
        var candidate = raw.trim()
        noiseSuffixes.forEach { suffix ->
            if (candidate.lowercase(Locale.ROOT).endsWith(suffix)) {
                candidate = candidate.dropLast(suffix.length).trim()
            }
        }
        candidate = candidate
            .replace(Regex("""\s+"""), " ")
            .trimEnd('.', ',', '-', ':')
            .trim()
        if (candidate.length < 2) return null
        // Reject anything that is only a payment keyword, not a person.
        if (candidate.lowercase(Locale.ROOT) in setOf("upi", "bank", "your", "the")) return null
        return candidate
    }

    private fun formatPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }.takeLast(10)
        return "+91 ${digits.substring(0, 5)} ${digits.substring(5)}"
    }
}
