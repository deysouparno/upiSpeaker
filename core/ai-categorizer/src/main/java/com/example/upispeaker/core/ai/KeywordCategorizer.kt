package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.database.TransactionCategory
import java.util.Locale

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
