package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.DIRECTION_ANY
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.DIRECTION_CREDIT
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.DIRECTION_DEBIT
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.SOURCE_AI
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.SOURCE_USER
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantKnowledgeTest {

    private fun rule(
        key: String,
        name: String = key,
        category: TransactionCategory = TransactionCategory.SHOPPING,
        aliases: List<String> = emptyList(),
        direction: String = DIRECTION_ANY,
        hits: Int = 0,
        confidence: Float = 1f,
        source: String = SOURCE_USER
    ) = MerchantRuleEntity(
        normalizedKey = key,
        displayName = name,
        category = category,
        sampleSnippet = "INR 100 debited towards $name",
        updatedAt = 0L,
        aliases = aliases,
        direction = direction,
        hits = hits,
        confidence = confidence,
        source = source
    )

    private fun input(
        raw: String,
        merchant: String? = null,
        direction: TransactionDirection = TransactionDirection.DEBIT
    ) = CategorizationInput(
        direction = direction,
        merchantOrVpa = merchant,
        rawMessage = raw
    )

    @Test
    fun normalize_dropsBoilerplateAmountsAndReferences() {
        assertEquals(
            "sbi credi",
            MerchantKeys.normalize(
                "INR 7,032.66 debited towards UPI/DR/D619650915942/SBI Credi"
            )
        )
        assertEquals("amazon", MerchantKeys.normalize("Amazon Bank Ltd."))
    }

    @Test
    fun resolve_matchesTheExactMerchantKey() {
        val rules = listOf(rule("swiggy", "Swiggy", TransactionCategory.FOOD))

        val match = MerchantGraph(rules)
            .resolve(input("INR 500 debited towards swiggy@axisbank", "swiggy@axisbank"))

        assertEquals("swiggy", match?.normalizedKey)
    }

    @Test
    fun resolve_matchesAKnownAlias() {
        val rules = listOf(
            rule(
                "sbi credi",
                "SBI Credit Card",
                TransactionCategory.BILL_PAYMENTS,
                aliases = listOf("sbi credit card")
            )
        )

        val match = MerchantGraph(rules)
            .resolve(input("INR 7032 debited towards SBI CREDIT CARD", "SBI CREDIT CARD"))

        assertEquals("sbi credi", match?.normalizedKey)
    }

    @Test
    fun resolve_matchesWhenEveryMerchantTokenIsPresent() {
        val rules = listOf(rule("hdfc card", "HDFC Card", TransactionCategory.BILL_PAYMENTS))

        val match = MerchantGraph(rules)
            .resolve(input("INR 2000 debited. HDFC card bill payment done"))

        assertEquals("hdfc card", match?.normalizedKey)
    }

    @Test
    fun resolve_neverCrossesCreditAndDebitRules() {
        val rules = listOf(
            rule(
                "manjushri dey",
                "Manjushri Dey",
                TransactionCategory.MONEY_TRANSFER,
                direction = DIRECTION_CREDIT
            )
        )
        val graph = MerchantGraph(rules)

        assertNull(graph.resolve(input("Sent Rs.1.00 To Manjushri Dey", "Manjushri Dey")))
        assertNotNull(
            graph.resolve(
                input(
                    "Received from Manjushri Dey",
                    "Manjushri Dey",
                    TransactionDirection.CREDIT
                )
            )
        )
    }

    @Test
    fun selfLearnedRule_needsASecondSightingBeforeItAnswers() {
        val fresh = rule(
            "swiggy",
            "Swiggy",
            TransactionCategory.FOOD,
            direction = DIRECTION_DEBIT,
            hits = 1,
            confidence = 0.55f,
            source = SOURCE_AI
        )
        val graph = MerchantGraph(listOf(fresh))
        val message = input("INR 500 debited towards Swiggy", "Swiggy")

        // Related enough to become prompt context, not yet trusted to answer alone.
        assertNull(graph.resolve(message))
        assertEquals(1, graph.retrieve(message).size)

        val reinforced = fresh.copy(hits = 2, confidence = 0.7f)
        assertNotNull(MerchantGraph(listOf(reinforced)).resolve(message))
    }

    @Test
    fun retrieve_neverLeaksIrrelevantMerchants() {
        val rules = listOf(
            rule("manjushri dey", "Manjushri Dey", TransactionCategory.MONEY_TRANSFER),
            rule("sbi credi", "SBI Credit Card", TransactionCategory.BILL_PAYMENTS)
        )

        val retrieved = MerchantGraph(rules).retrieve(
            input("INR 7032 debited towards UPI/DR/D619650915942/SBI Credi")
        )

        assertEquals(1, retrieved.size)
        assertEquals("sbi credi", retrieved.first().normalizedKey)
    }

    @Test
    fun retrieve_capsTheContextAndHonoursExclusions() {
        val rules = listOf(
            rule("swiggy", "Swiggy", TransactionCategory.FOOD),
            rule("zomato", "Zomato", TransactionCategory.FOOD),
            rule("blinkit", "Blinkit", TransactionCategory.GROCERIES),
            rule("zepto", "Zepto", TransactionCategory.GROCERIES),
            rule("bigbasket", "BigBasket", TransactionCategory.GROCERIES)
        )
        val message = input("INR 100 debited towards Swiggy Zomato Blinkit Zepto BigBasket")
        val graph = MerchantGraph(rules)

        assertEquals(MERCHANT_RETRIEVAL_LIMIT, graph.retrieve(message).size)
        assertTrue(graph.retrieve(message, excludeKey = "swiggy").none {
            it.normalizedKey == "swiggy"
        })
    }

    @Test
    fun learn_newMerchantStartsOnProbation() {
        val learned = planMerchantLearning(
            input = input(
                "INR 500 debited towards UPI/DR/D619650915942/SBI Credi",
                "SBI Credi"
            ),
            merchantName = "SBI Credit Card",
            category = TransactionCategory.BILL_PAYMENTS,
            rules = emptyList()
        )

        assertNotNull(learned)
        assertEquals("sbi credi", learned!!.normalizedKey)
        assertEquals(SOURCE_AI, learned.source)
        assertEquals(1, learned.hits)
        assertEquals(0.55f, learned.confidence, 0.001f)
        assertEquals(DIRECTION_DEBIT, learned.direction)
        assertFalse(learned.canAutoApply)
    }

    @Test
    fun learn_repeatedAgreementPromotesTheNode() {
        val existing = rule(
            "sbi credi",
            "SBI Credit Card",
            TransactionCategory.BILL_PAYMENTS,
            direction = DIRECTION_DEBIT,
            hits = 1,
            confidence = 0.55f,
            source = SOURCE_AI
        )

        val learned = planMerchantLearning(
            input = input("INR 500 debited towards UPI/DR/D619650915942/SBI Credi", "SBI Credi"),
            merchantName = "SBI Credit Card",
            category = TransactionCategory.BILL_PAYMENTS,
            rules = listOf(existing)
        )

        assertNotNull(learned)
        assertEquals("sbi credi", learned!!.normalizedKey)
        assertEquals(2, learned.hits)
        assertEquals(0.7f, learned.confidence, 0.001f)
        assertTrue(learned.canAutoApply)
    }

    @Test
    fun learn_categoryFlipPutsTheNodeBackOnProbation() {
        val existing = rule(
            "swiggy",
            "Swiggy",
            TransactionCategory.FOOD,
            direction = DIRECTION_DEBIT,
            hits = 2,
            confidence = 0.7f,
            source = SOURCE_AI
        )

        val learned = planMerchantLearning(
            input = input("INR 500 debited towards Swiggy", "Swiggy"),
            merchantName = "Swiggy",
            category = TransactionCategory.GROCERIES,
            rules = listOf(existing)
        )

        assertEquals(0, learned?.hits)
        assertEquals(0.55f, learned!!.confidence, 0.001f)
    }

    @Test
    fun learn_neverOverwritesAUserRule() {
        val existing = rule("sbi credi", "SBI Credit Card", TransactionCategory.BILL_PAYMENTS)

        val learned = planMerchantLearning(
            input = input("INR 500 debited towards SBI Credi", "SBI Credi"),
            merchantName = "SBI Card",
            category = TransactionCategory.SHOPPING,
            rules = listOf(existing)
        )

        assertNull(learned)
    }

    @Test
    fun userCorrection_overwritesTheMatchingNodeInPlace() {
        val existing = rule(
            "swiggy",
            "Swiggy",
            TransactionCategory.FOOD,
            direction = DIRECTION_DEBIT,
            hits = 1,
            confidence = 0.55f,
            source = SOURCE_AI
        )

        val corrected = planUserCorrection(
            input = input("INR 500 debited towards Swiggy", "Swiggy"),
            displayName = "Swiggy Instamart",
            category = TransactionCategory.GROCERIES,
            rules = listOf(existing)
        )

        assertNotNull(corrected)
        assertEquals("swiggy", corrected!!.normalizedKey)
        assertEquals("Swiggy Instamart", corrected.displayName)
        assertEquals(TransactionCategory.GROCERIES, corrected.category)
        assertEquals(SOURCE_USER, corrected.source)
        assertEquals(1f, corrected.confidence, 0.001f)
        assertTrue(corrected.canAutoApply)
    }
}
