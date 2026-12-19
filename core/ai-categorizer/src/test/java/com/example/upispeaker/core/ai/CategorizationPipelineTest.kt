package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategorizationPipelineTest {

    private val keyword = InstantKeywordCategorizer()

    private fun categorize(
        raw: String,
        direction: TransactionDirection = TransactionDirection.DEBIT,
        hint: String? = null
    ) = runBlocking {
        keyword.categorize(CategorizationInput(direction, hint, raw))
    }

    private fun rule(key: String, name: String, category: TransactionCategory) =
        MerchantRuleEntity(
            normalizedKey = key,
            displayName = name,
            category = category,
            sampleSnippet = "INR 100 debited towards $name",
            updatedAt = 0L
        )

    @Test
    fun cleanMessageNoise_stripsBalanceFooter() {
        assertEquals(
            "INR 500.00 debited towards VPA swiggy@axisbank.",
            cleanMessageNoise("INR 500.00 debited towards VPA swiggy@axisbank. Avl Bal: INR 12,345.67")
        )
    }

    @Test
    fun cleanMessageNoise_stripsHelplineFooter() {
        assertEquals(
            "Rs.100 debited.",
            cleanMessageNoise("Rs.100 debited. Not You? Call 1800 1234")
        )
    }

    @Test
    fun cleanMessageNoise_collapsesReferenceNumbers() {
        val cleaned = cleanMessageNoise("UPI/DR/D619650915942/PRANAV PR")
        assertTrue(cleaned.contains("<REF>"))
        assertFalse(cleaned.contains("619650915942"))
    }

    @Test
    fun instamart_isGroceriesNotFood() {
        assertEquals(
            TransactionCategory.GROCERIES,
            categorize("Payment to Swiggy Instamart").category
        )
    }

    @Test
    fun shortKeyword_matchesWholeWordOnly() {
        assertNotEquals(
            TransactionCategory.TRAVEL,
            categorize("Cholamandalam finance debit").category
        )
        assertEquals(
            TransactionCategory.TRAVEL,
            categorize("Payment to Ola cabs").category
        )
    }

    @Test
    fun creditCardBill_isBillPayments() {
        assertEquals(
            TransactionCategory.BILL_PAYMENTS,
            categorize("SBI Credi credit card bill payment").category
        )
    }

    @Test
    fun prompt_includesSourceAppAndLearnedRules() {
        val prompt = buildCategorizationPrompt(
            CategorizationInput(
                direction = TransactionDirection.CREDIT,
                merchantOrVpa = null,
                rawMessage = "Yay! Cashback received. You've won ₹2",
                sourceApp = "Paytm"
            ),
            listOf(rule("sbi credi", "SBI Credit Card", TransactionCategory.BILL_PAYMENTS))
        )

        assertTrue(prompt.contains("Source App: Paytm"))
        assertTrue(prompt.contains("Known merchant mappings (highest priority):"))
        assertTrue(prompt.contains("SBI Credit Card"))
        assertTrue(prompt.contains("BILL_PAYMENTS"))
    }

    @Test
    fun prompt_injectsAtMostThreeRules() {
        val rules = (1..7).map { rule("key$it", "Merchant $it", TransactionCategory.SHOPPING) }

        val prompt = buildCategorizationPrompt(
            CategorizationInput(TransactionDirection.DEBIT, null, "INR 10 debited"),
            rules
        )

        assertTrue(prompt.contains("Merchant 3"))
        assertFalse(prompt.contains("Merchant 4"))
        assertFalse(prompt.contains("Merchant 7"))
    }

    @Test
    fun prompt_truncatesLongSnippetsIntoABoundedBlock() {
        val longSnippet = "INR 1 debited towards ".repeat(20)
        val rules = (1..3).map {
            MerchantRuleEntity(
                normalizedKey = "key$it",
                displayName = "Merchant $it",
                category = TransactionCategory.SHOPPING,
                sampleSnippet = longSnippet,
                updatedAt = 0L
            )
        }

        val prompt = buildCategorizationPrompt(
            CategorizationInput(TransactionDirection.DEBIT, null, "INR 10 debited"),
            rules
        )
        val block = prompt.substringAfter("Known merchant mappings (highest priority):")

        assertTrue(block.length <= MERCHANT_CONTEXT_BUDGET + 2)
        assertFalse(block.contains(longSnippet))
    }

    @Test
    fun prompt_hasNoLearnedSectionWhenNoRules() {
        val prompt = buildCategorizationPrompt(
            CategorizationInput(TransactionDirection.DEBIT, null, "INR 10 debited"),
            emptyList()
        )

        assertFalse(prompt.contains("User-corrected patterns"))
    }

    @Test
    fun backgroundBlockedError_isRetriedNotFailed() {
        val error = "GenAiException: Feature is blocked in background. " +
            "errorCode=30 aiCoreErrorCode=30 aiCoreErrorType=BACKGROUND_USE_BLOCKED"

        assertTrue(isRetryableAiError(error))
    }

    @Test
    fun modelNotReadyError_isRetriedNotFailed() {
        assertTrue(isRetryableAiError("GenAiException: still preparing errorCode=8 aiCoreErrorCode=8"))
    }

    @Test
    fun realModelError_isNotRetried() {
        assertFalse(
            isRetryableAiError(
                "GenAiException: structured output failed errorCode=-105 aiCoreErrorCode=-110"
            )
        )
    }
}
