package com.example.upispeaker

import com.example.upispeaker.data.MerchantRuleEntity
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.google.mlkit.genai.common.ExperimentalGenAiApi
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateTypedContentRequest
import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

data class CategorizationInput(
    val direction: TransactionDirection,
    val merchantOrVpa: String?,
    val rawMessage: String,
    /** UPI app name for CREDIT rows where the text never names the app (e.g. Paytm cashback). */
    val sourceApp: String? = null
)

data class CategorizationResult(
    val merchantName: String?,
    val category: TransactionCategory,
    /** Exact prompt sent to the model, for the AI inspector. */
    val inputText: String? = null,
    /** Raw structured output returned by the model, for the AI inspector. */
    val rawOutput: String? = null
)

interface TransactionCategorizer {
    suspend fun isAvailable(): Boolean = true

    /**
     * Distinguishes "no on-device model ever" from "model still downloading", so the
     * processor can finalize rows with the keyword fallback only in the former case.
     */
    suspend fun availability(): CategorizerAvailability =
        if (isAvailable()) CategorizerAvailability.AVAILABLE else CategorizerAvailability.UNAVAILABLE

    suspend fun categorize(
        input: CategorizationInput,
        learnedRules: List<MerchantRuleEntity> = emptyList()
    ): CategorizationResult?
}

enum class CategorizerAvailability { AVAILABLE, PREPARING, UNAVAILABLE }

/** Carries the exact prompt plus full error details when an AI call fails. */
class AiCategorizationException(
    val prompt: String,
    val errorDetails: String,
    cause: Throwable? = null
) : Exception(errorDetails, cause)

internal fun describeAiError(error: Throwable): String {
    val parts = mutableListOf<String>()
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 4) {
        val label = current::class.java.simpleName
        val message = current.message
        parts += if (message.isNullOrBlank()) label else "$label: $message"
        if (current is GenAiException) {
            parts += "errorCode=${current.errorCode} " +
                "aiCoreErrorCode=${current.aiCoreErrorCode} " +
                "aiCoreErrorType=${current.aiCoreErrorType}"
        }
        current = current.cause
        depth++
    }
    return parts.joinToString(" | ")
}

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

/**
 * Immediate, dependency-free categorization used in the background so a transaction
 * already has a category before Gemini Nano runs in the foreground.
 */
class InstantKeywordCategorizer : TransactionCategorizer {

    override suspend fun categorize(
        input: CategorizationInput,
        learnedRules: List<MerchantRuleEntity>
    ): CategorizationResult {
        val haystack = "${input.merchantOrVpa.orEmpty()} ${input.rawMessage}".lowercase(Locale.ROOT)

        val category = categoryRules.firstOrNull { (_, keywords) ->
            keywords.any { matchesKeyword(haystack, it) }
        }?.first

        val merchant = merchantAliases.entries
            .firstOrNull { haystack.contains(it.key) }
            ?.value

        return CategorizationResult(
            merchant,
            category ?: TransactionCategory.MONEY_TRANSFER
        )
    }

    /**
     * Short keywords ("ola", "jio", "sip", "shell") must match whole words, otherwise
     * they fire inside unrelated words. Longer keywords are specific enough for `contains`.
     */
    private fun matchesKeyword(haystack: String, keyword: String): Boolean =
        if (keyword.length <= 5) {
            Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(haystack)
        } else {
            haystack.contains(keyword)
        }

    private companion object {
        val merchantAliases = mapOf(
            "bundl" to "Swiggy",
            "swiggy" to "Swiggy",
            "zomato" to "Zomato",
            "blinkit" to "Blinkit",
            "zepto" to "Zepto",
            "bigbasket" to "BigBasket",
            "amazon" to "Amazon",
            "flipkart" to "Flipkart",
            "uber" to "Uber",
            "ola" to "Ola",
            "irctc" to "IRCTC",
            "netflix" to "Netflix",
            "hotstar" to "Hotstar",
            "jio" to "Jio",
            "airtel" to "Airtel",
            "apollo" to "Apollo Pharmacy",
            "pharmeasy" to "PharmEasy"
        )

        // Order matters: the first matching category wins, so GROCERIES must precede FOOD
        // for "swiggy instamart".
        val categoryRules = listOf(
            TransactionCategory.GROCERIES to listOf(
                "blinkit", "zepto", "bigbasket", "grocery", "instamart", "dmart", "supermarket"
            ),
            TransactionCategory.BILL_PAYMENTS to listOf(
                "credit card", "credi", "cc bill", "electricity", "broadband", "recharge",
                "gas bill", "water bill", "jio", "airtel", "vodafone"
            ),
            TransactionCategory.FOOD to listOf(
                "swiggy", "zomato", "restaurant", "cafe", "dominos", "kfc", "mcdonald", "pizza", "food"
            ),
            TransactionCategory.FUEL to listOf(
                "petrol", "fuel", "hpcl", "bpcl", "iocl", "shell"
            ),
            TransactionCategory.TRAVEL to listOf(
                "uber", "ola", "rapido", "irctc", "metro", "makemytrip", "redbus", "indigo", "airline", "hotel"
            ),
            TransactionCategory.SHOPPING to listOf(
                "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa"
            ),
            TransactionCategory.INSURANCE to listOf(
                "insurance", "policybazaar", "acko", "star health", "lic of india", "max life"
            ),
            TransactionCategory.ENTERTAINMENT to listOf(
                "netflix", "hotstar", "spotify", "bookmyshow", "prime video", "pvr", "movie"
            ),
            TransactionCategory.INVESTMENT to listOf(
                "zerodha", "groww", "upstox", "mutual fund", "sip", "indmoney", "smallcase"
            ),
            TransactionCategory.CASHBACK to listOf("cashback", "reward"),
            TransactionCategory.SERVICES to listOf(
                "urban company", "salon", "repair", "plumber", "laundry", "service"
            ),
            TransactionCategory.BUSINESS_EXPENSE to listOf(
                "business", "gst", "vendor", "invoice"
            )
        )
    }
}

@Generable(description = "Categorization of a UPI transaction")
data class AiCategorization(
    @Guide(description = "Short, clean display name of the merchant, for example Swiggy")
    val merchantName: String,
    @Guide(
        description = "Best matching transaction category",
        enumValues = [
            "MONEY_TRANSFER", "INSURANCE", "BILL_PAYMENTS", "FOOD", "SHOPPING", "GROCERIES",
            "FUEL", "MISCELLANEOUS", "ENTERTAINMENT", "INVESTMENT", "BUSINESS_EXPENSE",
            "CASHBACK", "SERVICES", "TRAVEL"
        ]
    )
    val category: String
)

/**
 * Gemini Nano categorizer using ML Kit's GenAI Prompt API with structured output.
 *
 * AICore blocks inference from a NotificationListenerService (BACKGROUND_USE_BLOCKED),
 * so [categorize] must be called from a foreground context such as the app UI.
 */
@OptIn(ExperimentalGenAiApi::class)
class GeminiNanoCategorizer : TransactionCategorizer {

    private val modelMutex = Mutex()
    private var model: GenerativeModel? = null

    override suspend fun isAvailable(): Boolean = model() != null

    override suspend fun availability(): CategorizerAvailability {
        if (model() != null) return CategorizerAvailability.AVAILABLE
        return modelMutex.withLock {
            // The model can only be non-null here if it appeared after the first check,
            // in which case it is usable.
            if (model != null) return@withLock CategorizerAvailability.AVAILABLE
            try {
                val client = Generation.getClient()
                val status = client.checkStatus()
                val hasStructuredOutput = Feature.STRUCTURED_OUTPUT in client.getAvailableFeatures()
                client.close()
                when {
                    status == FeatureStatus.AVAILABLE && hasStructuredOutput ->
                        CategorizerAvailability.AVAILABLE
                    status == FeatureStatus.DOWNLOADABLE || status == FeatureStatus.DOWNLOADING ->
                        CategorizerAvailability.PREPARING
                    else -> CategorizerAvailability.UNAVAILABLE
                }
            } catch (e: Exception) {
                CategorizerAvailability.UNAVAILABLE
            }
        }
    }

    override suspend fun categorize(
        input: CategorizationInput,
        learnedRules: List<MerchantRuleEntity>
    ): CategorizationResult? {
        val client = model() ?: return null
        val prompt = buildCategorizationPrompt(input, learnedRules)
        try {
            val request = GenerateContentRequest.Builder(TextPart(prompt)).apply {
                // Deterministic extraction: the same message must always map to the same merchant.
                temperature = 0.0f
                maxOutputTokens = 64
            }.build()
            val response = client.generateContent(
                generateTypedContentRequest(request, AiCategorization::class)
            )
            val ai = response.candidates.firstOrNull()?.response ?: return null
            return CategorizationResult(
                merchantName = ai.merchantName.trim().takeIf { it.isNotEmpty() },
                category = TransactionCategory.entries
                    .firstOrNull { it.name == ai.category.trim().uppercase(Locale.ROOT) }
                    ?: TransactionCategory.MISCELLANEOUS,
                inputText = prompt,
                rawOutput = """{"merchantName":"${ai.merchantName}","category":"${ai.category}"}"""
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AiCategorizationException(prompt, describeAiError(e), e)
        }
    }

    /** Created lazily under a lock so concurrent callers can't leak model instances. */
    private suspend fun model(): GenerativeModel? {
        model?.let { return it }
        return modelMutex.withLock {
            model?.let { return@withLock it }
            try {
                val client = Generation.getClient()
                if (client.checkStatus() == FeatureStatus.AVAILABLE &&
                    Feature.STRUCTURED_OUTPUT in client.getAvailableFeatures()
                ) {
                    client.also { model = it }
                } else {
                    client.close()
                    null
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}
