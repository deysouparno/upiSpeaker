package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection
import java.math.BigDecimal

data class ParsedSmsTransaction(
    val amount: String,
    val direction: TransactionDirection,
    val upiRefId: String?,
    val merchantOrVpa: String?,
    val vpa: String?,
    val maskedMessage: String
)

/** Why a payment-like SMS could not be auto-added and needs a human decision. */
enum class SmsReviewReason {
    MULTIPLE_AMOUNTS,
    CONFLICTING_DIRECTION,
    MISSING_DIRECTION,
    UNMARKED_AMOUNT,
    BALANCE_UNCERTAIN,
    REFUND_UNCERTAIN,
    PAYMENT_LIKE_UNCLASSIFIED
}

/**
 * A payment-like SMS that the strict parser refused to auto-add.
 *
 * [maskedMessage] is the only text kept: account numbers are masked and the
 * unmasked notification body is never persisted.
 */
data class SmsReviewCandidate(
    val maskedMessage: String,
    val amount: String?,
    val direction: TransactionDirection?,
    val reason: SmsReviewReason,
    val upiRefId: String? = null,
    val vpa: String? = null,
    val merchantOrVpa: String? = null
)

/** Outcome of inspecting one SMS notification. */
sealed interface SmsClassification {
    /** Safe to store and act on without asking the user. */
    data class AutoAdd(val transaction: ParsedSmsTransaction) : SmsClassification

    /** Payment-like, but not safe to classify: keep it for review, never announce it. */
    data class NeedsReview(val candidate: SmsReviewCandidate) : SmsClassification

    /** OTP, failure, promotion, balance-only or unrelated: store nothing. */
    data object Ignored : SmsClassification
}

/**
 * Fast, private, on-device parser for bank SMS notifications.
 *
 * The strict path is deliberately conservative: it extracts *every* currency-marked
 * amount, validates comma grouping, associates a direction verb with the selected
 * amount (not with a verb elsewhere in the message) and only auto-adds when exactly one
 * payment amount and one direction remain. Anything ambiguous becomes a
 * [SmsClassification.NeedsReview] candidate instead of being guessed.
 */
object SmsTransactionFilter {

    // --- Amounts -------------------------------------------------------------

    private val currencyAmountRegex = Regex(
        """(?i)(?<![\d,.])(?:₹|\bINR\b|\bRs\.?)\s*((?:\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3}|\d+)(?:\.\d{1,2})?)(?![\d,]|\.\d)"""
    )
    private val malformedCurrencyAmountRegex = Regex(
        """(?i)(?:₹|\bINR\b|\bRs\.?)\s*(\d[\d,.]*)"""
    )
    private val bareAmountRegex = Regex(
        """(?<![\w,.])(\d{2,7}(?:\.\d{1,2})?)(?![\w,.%])"""
    )
    private val balanceWordRegex = Regex("""(?i)\b(?:avl|avlb|avail|available|bal|balance)\b""")
    private val balanceSuffixRegex =
        Regex("""(?i)^\s*(?:is\s*)?(?:your\s*)?(?:available\s*)?(?:bal|balance)\b""")

    // --- Direction -----------------------------------------------------------

    private val debitVerbRegex = Regex(
        """(?i)\b(?:debited|deducted|withdrawn|spent|paid|sent|transferred)\b"""
    )
    private val creditVerbRegex = Regex(
        """(?i)\b(?:credited|received|deposited)\b"""
    )
    private val cardSpendRegex = Regex("""(?i)\b(?:was\s+made\s+using|made\s+using)\b""")
    private val cardContextRegex = Regex(
        """(?i)\b(?:credit\s+card|debit\s+card|card\s+(?:no|ending|xx+|\d{4})|cc\s+\d{4})\b"""
    )
    private val refundRegex = Regex("""(?i)\b(?:refund(?:ed)?|revers(?:ed|al)|chargeback)\b""")

    // --- Context gates -------------------------------------------------------

    private val otpRegex = Regex(
        """(?i)\b(?:otp|one[-\s]?time\s+password|verification\s+code)\b"""
    )
    private val strongTransactionVerbRegex = Regex(
        """(?i)\b(?:debited|credited|deducted|withdrawn|spent|paid|sent|transferred|received|deposited)\b"""
    )
    private val failureRegex = Regex(
        """(?i)\b(?:failed|declined|unsuccessful|not\s+processed|cancelled|canceled|timed\s+out)\b"""
    )
    private val promoMarkerRegex = Regex(
        """(?i)\b(?:offer|cashback|discount|win|winner|prize|coupon|apply\s+now|book\s+now|valid\s+(?:till|until)|limited\s+period|click\s+here|t&c)\b"""
    )
    private val paymentContextRegex = Regex(
        """(?i)\b(?:upi|txn|transaction|payment|bank|a/?c|account|card|vpa|imps|neft|rtgs)\b"""
    )

    // --- Identity ------------------------------------------------------------

    private val vpaRegex = Regex(
        """(?<![\w.+-])([A-Za-z0-9][A-Za-z0-9._-]{1,63})@([A-Za-z][A-Za-z0-9]{1,19})(?:\.[A-Za-z]{2,10})?(?![\w-]|\.\w)"""
    )
    private val accountRegex = Regex(
        """(?i)\b(a/?c|account|acct)(?:\s*(?:no\.?|number))?\s*[:#]?\s*[xX*]*\d{2,}"""
    )
    private val refRegexes = listOf(
        // "UPI Ref No 123", "UPI: 123", "via UPI 123" - UPI itself is the label.
        Regex(
            """(?i)\bupi\b(?:\s*ref(?:erence)?\.?\s*(?:no\.?|number)?)?\s*[:#-]?\s*(\d{10,16})"""
        ),
        Regex(
            """(?i)\b(?:ref(?:erence)?\s*(?:no\.?|number)?|rrn|utr(?:\s*no\.?)?)\s*[:#-]?\s*(\d{10,16})"""
        )
    )

    private const val DIRECTION_PROXIMITY = 90
    private const val CARD_CONTEXT_PROXIMITY = 60
    private const val BARE_AMOUNT_PROXIMITY = 40
    private const val BALANCE_PREFIX_WINDOW = 32
    private const val BALANCE_SUFFIX_WINDOW = 20

    // --- Public entry points -------------------------------------------------

    /** Strict parse: returns a transaction only when auto-add is unambiguous. */
    fun parse(text: String): ParsedSmsTransaction? =
        (classify(text) as? SmsClassification.AutoAdd)?.transaction

    /**
     * Full classification used by the notification listener and the paste page.
     *
     * @param learnedSender true when the user explicitly remembered this sender's format.
     * It may keep a payment-like message in review, but it never bypasses amount,
     * direction, OTP/failure, balance or dedup checks.
     */
    fun classify(text: String, learnedSender: Boolean = false): SmsClassification {
        val message = text.trim()
        if (message.isEmpty()) return SmsClassification.Ignored

        val amounts = amountCandidates(message)
        val allHits = directionHits(message)
        val hasAnyDirection = allHits.isNotEmpty()

        if (isOtpOnly(message, hasAnyDirection, amounts.isNotEmpty())) {
            return SmsClassification.Ignored
        }

        val failure = failureRegex.find(message)
        if (failure != null) {
            val refund = refundRegex.find(message)
            if (refund == null || refundFailureNear(message, refund.range)) {
                return SmsClassification.Ignored
            }
        }

        val assignment = assignHitsToAmounts(amounts, allHits)

        if (amounts.isEmpty()) {
            return classifyWithoutCurrency(message, allHits, learnedSender)
        }

        val nonBalance = amounts.withIndex().filterNot { it.value.isBalance }

        when {
            nonBalance.size > 1 -> return review(
                message,
                amount = null,
                direction = null,
                reason = SmsReviewReason.MULTIPLE_AMOUNTS
            )

            nonBalance.isEmpty() -> {
                // Only balance-looking amounts. If a direction verb points at one, the
                // message is ambiguous rather than a pure balance alert: ask the user.
                val index = amounts.indices.firstOrNull {
                    assignment[it].orEmpty().isNotEmpty()
                } ?: return SmsClassification.Ignored
                val hits = assignment[index].orEmpty()
                return review(
                    message,
                    amount = amounts[index].amount,
                    direction = singleDirection(hits),
                    reason = SmsReviewReason.BALANCE_UNCERTAIN
                )
            }
        }

        val selectedIndex = nonBalance.single().index
        val selected = amounts[selectedIndex]
        val hits = assignment[selectedIndex].orEmpty()
        val directions = hits.map { it.direction }.distinct()

        if (directions.size > 1) {
            return review(
                message,
                selected.amount,
                direction = null,
                reason = SmsReviewReason.CONFLICTING_DIRECTION
            )
        }
        if (directions.isEmpty()) {
            // A promotion that merely mentions a price is not a payment.
            if (!hasAnyDirection && promoMarkerRegex.containsMatchIn(message)) {
                return SmsClassification.Ignored
            }
            if (!hasAnyDirection && !learnedSender &&
                !paymentContextRegex.containsMatchIn(message)
            ) {
                return SmsClassification.Ignored
            }
            return review(
                message,
                selected.amount,
                direction = null,
                reason = SmsReviewReason.MISSING_DIRECTION
            )
        }

        // "reversed" alone hints at a credit, but only an explicit credited/refunded
        // wording is safe enough to auto-add.
        if (hits.all { it.isRefundHint }) {
            return review(
                message,
                selected.amount,
                direction = directions.single(),
                reason = SmsReviewReason.REFUND_UNCERTAIN
            )
        }

        return SmsClassification.AutoAdd(
            assemble(
                maskedMessage = maskAccountNumbers(message),
                direction = directions.single(),
                amount = selected.amount,
                originalMessage = message
            )
        )
    }

    /** Best-effort direction for notification sources outside the strict SMS path. */
    fun detectDirection(text: String): TransactionDirection? =
        singleDirection(directionHits(text))

    /**
     * The single non-balance amount, or null when there is none or more than one.
     * Used by the UPI-app notification path, which has no bank-SMS context.
     */
    fun extractAmount(text: String): String? =
        amountCandidates(text).filterNot { it.isBalance }.singleOrNull()?.amount

    // --- Classification helpers ---------------------------------------------

    private fun classifyWithoutCurrency(
        message: String,
        hits: List<DirectionHit>,
        learnedSender: Boolean
    ): SmsClassification {
        if (hits.isEmpty()) {
            return if (paymentContextRegex.containsMatchIn(message) &&
                malformedCurrencyAmountRegex.containsMatchIn(message)
            ) {
                review(
                    message,
                    amount = null,
                    direction = null,
                    reason = SmsReviewReason.PAYMENT_LIKE_UNCLASSIFIED
                )
            } else {
                SmsClassification.Ignored
            }
        }

        val bare = nearestBareAmount(message, hits)
        if (bare == null) {
            // A currency marker with a malformed amount is still payment-like: keep it
            // for the user instead of silently discarding it.
            if (malformedCurrencyAmountRegex.containsMatchIn(message)) {
                return review(
                    message,
                    amount = null,
                    direction = singleDirection(hits),
                    reason = SmsReviewReason.PAYMENT_LIKE_UNCLASSIFIED
                )
            }
            return if (learnedSender) {
                review(
                    message,
                    amount = null,
                    direction = singleDirection(hits),
                    reason = SmsReviewReason.PAYMENT_LIKE_UNCLASSIFIED
                )
            } else {
                SmsClassification.Ignored
            }
        }

        if (isBalanceRange(message, bare.range)) return SmsClassification.Ignored

        val direction = singleDirection(hits)
        val reason = if (direction == null) {
            SmsReviewReason.CONFLICTING_DIRECTION
        } else {
            SmsReviewReason.UNMARKED_AMOUNT
        }
        // Never auto-add a bare number: it always needs a human confirmation.
        return review(message, bare.amount, direction, reason)
    }

    private fun review(
        message: String,
        amount: String?,
        direction: TransactionDirection?,
        reason: SmsReviewReason
    ): SmsClassification.NeedsReview {
        val vpa = extractVpa(message)
        return SmsClassification.NeedsReview(
            SmsReviewCandidate(
                maskedMessage = maskAccountNumbers(message),
                amount = amount,
                direction = direction,
                reason = reason,
                upiRefId = extractUpiRefId(message),
                vpa = vpa,
                merchantOrVpa = extractMerchant(message, direction, vpa)
            )
        )
    }

    /**
     * OTP/verification messages are dropped, but a real purchase that merely carries a
     * "never share your OTP" footer is not.
     */
    private fun isOtpOnly(
        message: String,
        hasDirection: Boolean,
        hasCurrencyAmount: Boolean
    ): Boolean {
        if (!otpRegex.containsMatchIn(message)) return false
        if (!hasCurrencyAmount) return true
        if (!hasDirection) return true
        // With an amount and a direction, the OTP is a security footer.
        return !strongTransactionVerbRegex.containsMatchIn(message)
    }

    private fun refundFailureNear(message: String, refundRange: IntRange): Boolean {
        val failure = failureRegex.find(message) ?: return false
        val distance = distance(refundRange, failure.range)
        return distance <= 24
    }

    // --- Amount candidates ---------------------------------------------------

    private data class AmountCandidate(
        val amount: String,
        val range: IntRange,
        val isBalance: Boolean
    )

    private fun amountCandidates(message: String): List<AmountCandidate> =
        currencyAmountRegex.findAll(message).mapNotNull { match ->
            val amount = normalizeAmount(match.groupValues[1]) ?: return@mapNotNull null
            AmountCandidate(
                amount = amount,
                range = match.range,
                isBalance = isBalanceRange(message, match.range)
            )
        }.toList()

    private fun isBalanceRange(message: String, range: IntRange): Boolean {
        val prefixStart = (range.first - BALANCE_PREFIX_WINDOW).coerceAtLeast(0)
        val prefix = message.substring(prefixStart, range.first)
        if (balanceWordRegex.containsMatchIn(prefix)) return true

        val suffixEnd = (range.last + 1 + BALANCE_SUFFIX_WINDOW).coerceAtMost(message.length)
        val suffix = message.substring(range.last + 1, suffixEnd)
        return balanceSuffixRegex.containsMatchIn(suffix)
    }

    /**
     * Indian ("12,34,567") and western ("1,234,567") grouping are both accepted, but a
     * mixed or truncated grouping ("1,23,45") is not.
     */
    internal fun isValidAmountGrouping(raw: String): Boolean {
        val integerPart = raw.substringBefore('.')
        if (',' !in integerPart) return true
        val groups = integerPart.split(',')
        if (groups.any { it.isEmpty() || it.any { ch -> !ch.isDigit() } }) return false

        val western = groups.first().length in 1..3 &&
            groups.drop(1).all { it.length == 3 }
        val indian = groups.size >= 2 &&
            groups.first().length in 1..2 &&
            groups.last().length == 3 &&
            groups.drop(1).dropLast(1).all { it.length == 2 }
        return western || indian
    }

    fun normalizeAmount(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!isValidAmountGrouping(trimmed)) return null
        val value = trimmed.replace(",", "").toBigDecimalOrNull() ?: return null
        if (value <= BigDecimal.ZERO) return null
        return try {
            value.setScale(2).toPlainString()
        } catch (e: ArithmeticException) {
            null
        }
    }

    private data class BareAmount(val amount: String, val range: IntRange)

    private fun nearestBareAmount(message: String, hits: List<DirectionHit>): BareAmount? {
        val candidates = bareAmountRegex.findAll(message).mapNotNull { match ->
            if (isDateOrRangeFragment(message, match.range)) return@mapNotNull null
            val value = normalizeAmount(match.groupValues[1]) ?: return@mapNotNull null
            BareAmount(value, match.range)
        }.toList()
        if (candidates.isEmpty()) return null
        return candidates
            .map { candidate ->
                candidate to hits.minOf { distance(candidate.range, it.range) }
            }
            .filter { (_, distance) -> distance <= BARE_AMOUNT_PROXIMITY }
            .minByOrNull { (_, distance) -> distance }
            ?.first
    }

    /** "29-11-26" and "15/12" are dates, not payment amounts; "500/-" is still money. */
    private fun isDateOrRangeFragment(message: String, range: IntRange): Boolean {
        val before = message.getOrNull(range.first - 1)
        val after = message.getOrNull(range.last + 1)
        if (before == '-' || before == '/') return true
        if (after == '-') return true
        if (after == '/' && message.getOrNull(range.last + 2)?.isDigit() == true) return true
        return false
    }

    // --- Direction -----------------------------------------------------------

    private data class DirectionHit(
        val direction: TransactionDirection,
        val range: IntRange,
        /** True when the hint comes from refund/reversal wording, not a credit verb. */
        val isRefundHint: Boolean = false
    )

    private fun directionHits(message: String): List<DirectionHit> {
        val hits = mutableListOf<DirectionHit>()
        debitVerbRegex.findAll(message).forEach {
            hits += DirectionHit(TransactionDirection.DEBIT, it.range)
        }
        creditVerbRegex.findAll(message).forEach {
            hits += DirectionHit(TransactionDirection.CREDIT, it.range)
        }
        cardSpendRegex.findAll(message).forEach { match ->
            if (cardContextNear(message, match.range)) {
                hits += DirectionHit(TransactionDirection.DEBIT, match.range)
            }
        }
        refundRegex.findAll(message).forEach { match ->
            if (!refundFailureNear(message, match.range)) {
                hits += DirectionHit(
                    TransactionDirection.CREDIT,
                    match.range,
                    isRefundHint = true
                )
            }
        }
        return hits
    }

    private fun cardContextNear(message: String, range: IntRange): Boolean {
        val start = (range.first - CARD_CONTEXT_PROXIMITY).coerceAtLeast(0)
        val end = (range.last + CARD_CONTEXT_PROXIMITY).coerceAtMost(message.length)
        return cardContextRegex.containsMatchIn(message.substring(start, end))
    }

    private fun assignHitsToAmounts(
        amounts: List<AmountCandidate>,
        hits: List<DirectionHit>
    ): Map<Int, List<DirectionHit>> {
        if (amounts.isEmpty()) return emptyMap()
        val assignment = mutableMapOf<Int, MutableList<DirectionHit>>()
        for (hit in hits) {
            val nearest = amounts.indices
                .map { index -> index to distance(amounts[index].range, hit.range) }
                .filter { (_, distance) -> distance <= DIRECTION_PROXIMITY }
                .minByOrNull { (_, distance) -> distance }
                ?: continue
            assignment.getOrPut(nearest.first) { mutableListOf() } += hit
        }
        return assignment
    }

    private fun singleDirection(hits: List<DirectionHit>): TransactionDirection? =
        hits.map { it.direction }.distinct().singleOrNull()

    private fun distance(a: IntRange, b: IntRange): Int = when {
        a.last < b.first -> b.first - a.last
        b.last < a.first -> a.first - b.last
        else -> 0
    }

    // --- Identity extraction -------------------------------------------------

    private fun assemble(
        maskedMessage: String,
        direction: TransactionDirection,
        amount: String,
        originalMessage: String = maskedMessage
    ): ParsedSmsTransaction {
        val vpa = extractVpa(originalMessage)
        return ParsedSmsTransaction(
            amount = amount,
            direction = direction,
            upiRefId = extractUpiRefId(originalMessage),
            merchantOrVpa = extractMerchant(originalMessage, direction, vpa),
            vpa = vpa,
            maskedMessage = maskedMessage
        )
    }

    private fun extractVpa(text: String): String? =
        vpaRegex.find(text)?.value?.takeIf { it.length <= 80 }

    /**
     * Only a labelled reference is a UTR: a bare 12-digit number is a date, an account
     * number or a phone number just as often.
     */
    fun extractUpiRefId(text: String): String? =
        refRegexes.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }

    fun extractUtr(text: String): String? =
        extractUpiRefId(text)?.takeIf { it.length == 12 }

    fun maskAccountNumbers(text: String): String =
        accountRegex.replace(text) { match -> "${match.groupValues[1]} XXXX" }

    private fun extractMerchant(
        text: String,
        direction: TransactionDirection?,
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
