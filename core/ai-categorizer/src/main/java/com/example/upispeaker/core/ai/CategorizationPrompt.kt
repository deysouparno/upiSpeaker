package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import java.util.Locale

/** Balance and support footers that carry no categorization signal. */
private val NOISE_FOOTER_MARKERS = listOf(
    "clear bal",
    "avl bal",
    "avlb",
    "avbl",
    "available balance",
    "not you",
    "if not done",
    "call 1800",
    "sms block"
)

/** UTR / account numbers, optionally prefixed by a single letter such as "D619650915942". */
private val LONG_REF_REGEX = Regex("""\b[A-Za-z]?\d{10,16}\b""")

/**
 * Strips bank boilerplate and reference numbers before the text reaches the model.
 * Keeps the semantic part of the message only, so the prompt stays small and focused.
 */
internal fun cleanMessageNoise(raw: String): String {
    val lower = raw.lowercase(Locale.ROOT)
    val cutIndex = NOISE_FOOTER_MARKERS
        .mapNotNull { marker -> lower.indexOf(marker).takeIf { it >= 0 } }
        .minOrNull()
    val withoutFooter = if (cutIndex != null) raw.substring(0, cutIndex) else raw
    return withoutFooter
        .replace(LONG_REF_REGEX, "<REF>")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

internal fun buildCategorizationPrompt(
    input: CategorizationInput,
    relevantRules: List<MerchantRuleEntity>
): String = buildString {
    appendLine("Extract the merchant and category for a UPI transaction in India.")
    appendLine(
        "Direction: ${input.direction.name} " +
            "(${if (input.direction == TransactionDirection.DEBIT) "money sent" else "money received"})"
    )
    input.sourceApp?.let { appendLine("Source App: $it") }
    input.merchantOrVpa?.let { appendLine("Candidate merchant/VPA: $it") }
    appendLine("Msg: ${cleanMessageNoise(input.rawMessage).take(500)}")
    appendLine()
    appendLine("Rules:")
    appendLine("- DEBIT: the payee/recipient, after \"To \", \"towards \", or from UPI/DR/<REF>/<NAME>.")
    appendLine(
        "- CREDIT: the sender. If it is cashback or a reward with no sender, " +
            "use the Source App as merchantName and CASHBACK as category."
    )
    appendLine("- Expand truncated bank names: \"SBI Credi\" -> \"SBI Credit Card\" with BILL_PAYMENTS.")
    appendLine("- Person-to-person transfers -> MONEY_TRANSFER.")
    appendLine("- Credit card bills and utility bills -> BILL_PAYMENTS.")
    appendLine("- Swiggy Instamart, Blinkit, Zepto, BigBasket -> GROCERIES. Swiggy, Zomato, cafes -> FOOD.")
    appendLine("- merchantName: title case, at least 2 characters, never a single letter.")
    appendLine("Categories: ${TransactionCategory.entries.joinToString(", ") { it.name }}")
    appendLine()
    appendLine("Examples:")
    appendLine(
        "Msg: INR 7,032.66 debited towards UPI/DR/<REF>/SBI Credi -> " +
            "{merchantName: SBI Credit Card, category: BILL_PAYMENTS}"
    )
    appendLine(
        "Msg: Sent Rs.1.00 From HDFC Bank To Manjushri Dey -> " +
            "{merchantName: Manjushri Dey, category: MONEY_TRANSFER}"
    )
    appendLine(
        "App: Paytm | Msg: Yay! Cashback received. You've won ₹2 -> " +
            "{merchantName: Paytm, category: CASHBACK}"
    )

    // Only the nodes retrieved for this message are injected, never the whole graph, and
    // the block has a hard character budget in addition to the node cap.
    val contextLines = mutableListOf<String>()
    var budget = MERCHANT_CONTEXT_BUDGET
    for (rule in relevantRules.take(MERCHANT_RETRIEVAL_LIMIT)) {
        val line = "- Msg: ${rule.sampleSnippet.take(MERCHANT_SNIPPET_LIMIT)} -> " +
            "{merchantName: ${rule.displayName}, category: ${rule.category.name}}"
        if (line.length > budget) break
        contextLines += line
        budget -= line.length
    }

    if (contextLines.isNotEmpty()) {
        appendLine()
        appendLine("Known merchant mappings (highest priority):")
        contextLines.forEach { appendLine(it) }
    }
}
