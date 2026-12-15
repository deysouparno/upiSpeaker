package com.example.upispeaker

import com.example.upispeaker.data.CategorizationStatus
import com.example.upispeaker.data.MerchantRuleDao
import com.example.upispeaker.data.MerchantRuleEntity
import com.example.upispeaker.data.TransactionDao
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Foreground-only batch categorizer for rows left in [CategorizationStatus.PENDING_AI].
 *
 * AICore blocks inference from background components such as NotificationListenerService,
 * so the background service only stores rows; this processor drains the queue while the
 * app is visible. A [Mutex] guarantees a single active batch.
 *
 * The learned merchant graph is read once per batch and answered from memory: a proven node
 * categorizes a row without any model call, an unproven one only contributes a prompt line
 * when it is relevant, and a successful verdict feeds back into the graph.
 */
class PendingCategorizationProcessor(
    private val transactionDao: TransactionDao,
    private val merchantRuleDao: MerchantRuleDao,
    private val aiCategorizer: TransactionCategorizer = GeminiNanoCategorizer()
) {
    private val mutex = Mutex()

    suspend fun processPending() {
        mutex.withLock {
            // Rows blocked because the app was not visible get another chance now.
            transactionDao.requeueBackgroundBlockedFailures()

            val pending = transactionDao.getPendingAiTransactions()
            if (pending.isEmpty()) return

            when (aiCategorizer.availability()) {
                // The model is still downloading: keep rows queued and try again later.
                CategorizerAvailability.PREPARING -> return
                // No on-device model on this device: finalize with the keyword category
                // already assigned in the background instead of leaving rows stuck on the
                // "Analyzing" badge forever.
                CategorizerAvailability.UNAVAILABLE -> {
                    pending.forEach { completeWithKeyword(it) }
                    return
                }
                CategorizerAvailability.AVAILABLE -> Unit
            }

            // Self-learned nodes that never matched anything are noise; forget them first.
            merchantRuleDao.deleteStaleAiRules(System.currentTimeMillis() - STALE_RULE_AGE_MS)

            // One read per batch; the list is kept current as rows teach the graph.
            val rules = merchantRuleDao.getAllRules().toMutableList()
            for (transaction in pending) {
                if (!process(transaction, rules)) break
            }
        }
    }

    /** @return false when AICore refused the call because the app is not in the foreground. */
    private suspend fun process(
        transaction: UpiTransaction,
        rules: MutableList<MerchantRuleEntity>
    ): Boolean {
        // The row may have been handled by an earlier batch while this one was queued.
        if (transaction.categorizationStatus != CategorizationStatus.PENDING_AI.name) return true
        if (transaction.isManual) return true

        val input = transaction.categorizationInput()
        val graph = MerchantGraph(rules)

        // A rule may have been learned after the row was queued, or the graph may already
        // know this merchant well enough to answer without spending a prompt on it.
        graph.resolve(input)?.let { rule ->
            applyRule(transaction, rule)
            merchantRuleDao.recordRuleUse(rule.normalizedKey, System.currentTimeMillis())
            return true
        }

        val hint = TransactionTextHints.extractName(transaction.rawInterceptedText, input.direction)
        // Only the nodes that describe *this* message become prompt context.
        val context = graph.retrieve(input)

        return try {
            val result = aiCategorizer.categorize(input, context)
            if (result == null) {
                // Transient empty response: keep the row usable instead of failing it.
                completeWithKeyword(transaction)
                return true
            }
            // Never store single-letter garbage like "S": fall back to the regex hint.
            val name = TransactionTextHints.normalizeName(result.merchantName.orEmpty()) ?: hint
            transactionDao.update(
                transaction.copy(
                    merchantName = if (input.direction == TransactionDirection.DEBIT) {
                        name
                    } else {
                        transaction.merchantName
                    },
                    senderName = if (input.direction == TransactionDirection.CREDIT) {
                        name
                    } else {
                        transaction.senderName
                    },
                    category = result.category.name,
                    categorizationStatus = CategorizationStatus.AI_DONE.name,
                    aiPrompt = result.inputText,
                    aiRawOutput = result.rawOutput,
                    aiError = null,
                    aiEngineUsed = UpiTransaction.AI_ENGINE_GEMINI
                )
            )
            // A stored verdict is worth remembering, so the next identical message is free.
            planMerchantLearning(input, name, result.category, rules)?.let { learned ->
                merchantRuleDao.upsertRule(learned)
                rules.putRule(learned)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiCategorizationException) {
            handleFailure(transaction, e.prompt, e.errorDetails)
        } catch (e: Exception) {
            handleFailure(transaction, null, describeAiError(e))
        }
    }

    /**
     * AICore reports [GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED] when called without
     * foreground importance, and NOT_AVAILABLE while the model is still being prepared.
     * Both are temporary: keep the row queued instead of permanently marking it failed.
     */
    private suspend fun handleFailure(
        transaction: UpiTransaction,
        prompt: String?,
        error: String
    ): Boolean {
        if (isRetryableAiError(error)) return false
        markFailed(transaction, prompt, error)
        return true
    }

    private suspend fun completeWithKeyword(transaction: UpiTransaction) {
        if (transaction.categorizationStatus != CategorizationStatus.PENDING_AI.name) return
        transactionDao.update(
            transaction.copy(
                categorizationStatus = CategorizationStatus.AI_DONE.name,
                aiEngineUsed = UpiTransaction.AI_ENGINE_KEYWORD,
                aiError = null
            )
        )
    }

    private suspend fun applyRule(transaction: UpiTransaction, rule: MerchantRuleEntity) {
        val isDebit = transaction.direction == TransactionDirection.DEBIT.name
        transactionDao.update(
            transaction.copy(
                merchantName = if (isDebit) rule.displayName else transaction.merchantName,
                senderName = if (isDebit) transaction.senderName else rule.displayName,
                category = rule.category.name,
                categorizationStatus = CategorizationStatus.RULE_MATCHED.name,
                aiEngineUsed = UpiTransaction.AI_ENGINE_RULE
            )
        )
    }

    private suspend fun markFailed(transaction: UpiTransaction, prompt: String?, error: String) {
        transactionDao.update(
            transaction.copy(
                categorizationStatus = CategorizationStatus.AI_FAILED.name,
                aiPrompt = prompt ?: transaction.aiPrompt,
                aiError = error,
                aiEngineUsed = UpiTransaction.AI_ENGINE_GEMINI
            )
        )
    }

    private fun MutableList<MerchantRuleEntity>.putRule(rule: MerchantRuleEntity) {
        val index = indexOfFirst { it.normalizedKey == rule.normalizedKey }
        if (index >= 0) this[index] = rule else add(rule)
    }

    private companion object {
        /** A self-learned node that never fired in three months was a bad guess. */
        const val STALE_RULE_AGE_MS = 90L * 24 * 60 * 60 * 1000
    }
}

/**
 * Errors that only mean "try again when the app is in the foreground / the model is ready".
 * Everything else is a real failure and is surfaced in the inspector.
 */
internal fun isRetryableAiError(error: String): Boolean =
    error.contains("background", ignoreCase = true) ||
        error.contains("not_available", ignoreCase = true) ||
        Regex("""\berrorCode=8\b""").containsMatchIn(error)

/**
 * Regex pre-hints for Indian bank/UPI message formats, used both as prompt context
 * and as a fallback when the model returns junk.
 */
internal object TransactionTextHints {

    // "UPI/DR/D619650915942/PRANAV PR" or "UPI/P2A/123456789012/SOME NAME"
    private val slashUpi = Regex(
        """UPI/(?:DR|CR|P2A|P2M)/([A-Za-z0-9]+)/([^/\n]+)""",
        RegexOption.IGNORE_CASE
    )

    fun extractName(rawText: String, direction: TransactionDirection): String? {
        slashUpi.find(rawText)?.groupValues?.get(2)?.let { candidate ->
            normalizeName(candidate)?.let { return it }
        }
        return if (direction == TransactionDirection.CREDIT) {
            CreditSenderExtractor.extract(rawText)
        } else {
            null
        }
    }

    /**
     * Title-cases a raw name and rejects junk: "PRANAV PR" -> "Pranav Pr",
     * "S" -> null (never a single letter).
     */
    fun normalizeName(raw: String): String? {
        val cleaned = raw
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.', ',', '-', ':', ';', '/')
        if (cleaned.count { it.isLetter() } < 2) return null
        return cleaned.split(' ').joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }
}
