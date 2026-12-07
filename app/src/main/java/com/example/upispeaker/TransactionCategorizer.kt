package com.example.upispeaker

import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generateTypedContentRequest
import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide
import java.util.Locale

data class CategorizationInput(
    val direction: TransactionDirection,
    val merchantOrVpa: String?,
    val rawMessage: String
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

    suspend fun categorize(input: CategorizationInput): CategorizationResult?
}

/**
 * Immediate, dependency-free categorization used inside the notification
 * listener so a transaction already has a smart category before Gemini Nano runs.
 */
class InstantKeywordCategorizer : TransactionCategorizer {

    override suspend fun categorize(input: CategorizationInput): CategorizationResult {
        val haystack = "${input.merchantOrVpa.orEmpty()} ${input.rawMessage}".lowercase(Locale.ROOT)

        val category = categoryRules.firstOrNull { (_, keywords) ->
            keywords.any { haystack.contains(it) }
        }?.first

        val merchant = merchantAliases.entries
            .firstOrNull { haystack.contains(it.key) }
            ?.value

        if (category != null) {
            return CategorizationResult(merchant, category)
        }

        return CategorizationResult(merchant, TransactionCategory.MONEY_TRANSFER)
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

        val categoryRules = listOf(
            TransactionCategory.FOOD to listOf(
                "swiggy", "zomato", "restaurant", "cafe", "dominos", "kfc", "mcdonald", "pizza", "food"
            ),
            TransactionCategory.GROCERIES to listOf(
                "blinkit", "zepto", "bigbasket", "grocery", "instamart", "dmart", "supermarket"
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
            TransactionCategory.BILL_PAYMENTS to listOf(
                "jio", "airtel", "vodafone", "electricity", "broadband", "recharge", "gas bill", "water bill"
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
internal data class AiCategorization(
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
class GeminiNanoCategorizer : TransactionCategorizer {

    private var model: GenerativeModel? = null

    override suspend fun isAvailable(): Boolean = model() != null

    override suspend fun categorize(input: CategorizationInput): CategorizationResult? {
        val client = model() ?: return null
        val prompt = buildPrompt(input)
        val request = generateContentRequest(TextPart(prompt)) {
            temperature = 0.2f
            maxOutputTokens = 128
        }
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
    }

    private suspend fun model(): GenerativeModel? {
        model?.let { return it }
        return try {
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

    private fun buildPrompt(input: CategorizationInput): String = buildString {
        appendLine("Extract and categorize a UPI transaction for a personal finance app in India.")
        appendLine("Direction: ${input.direction.name} (${if (input.direction == TransactionDirection.DEBIT) "money sent" else "money received"})")
        input.merchantOrVpa?.let { appendLine("Regex pre-hint candidate name: $it") }
        appendLine("Raw message: ${input.rawMessage.take(500)}")
        appendLine()
        appendLine("merchantName rules:")
        appendLine("- DEBIT: the exact recipient/payee. CREDIT: the exact sender.")
        appendLine("- Slash-delimited strings like UPI/DR/<UTR>/<NAME> or UPI/P2A/<UTR>/<NAME> use <NAME>.")
        appendLine("- For VPA handles like name@bank, use the readable part (name).")
        appendLine("- Map known businesses: BUNDL TECHNOLOGIES -> Swiggy, NETFLIX -> Netflix.")
        appendLine("- Title-case person names: PRANAV PR -> Pranav Pr.")
        appendLine("- NEVER return a single letter or a name shorter than 2 characters.")
        append("category rules: pick the single best category from the allowed list.")
    }
}
