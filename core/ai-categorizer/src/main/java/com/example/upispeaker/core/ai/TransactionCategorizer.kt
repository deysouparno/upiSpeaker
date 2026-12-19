package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection

/**
 * The categorization contract, shared by the on-device model and the offline keyword
 * fallback, plus the small value types they exchange.
 */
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
