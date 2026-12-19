package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.database.TransactionCategory
import com.google.mlkit.genai.common.ExperimentalGenAiApi
import com.google.mlkit.genai.common.FeatureStatus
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
