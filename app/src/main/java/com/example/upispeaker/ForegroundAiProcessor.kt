package com.example.upispeaker

import com.example.upispeaker.data.AiStatus
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDao
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs the on-device AI only while the app is in the foreground.
 *
 * AICore blocks inference from background components such as
 * NotificationListenerService, so the background service merely stores PENDING
 * rows and this processor does extraction + categorization when the app opens.
 */
class ForegroundAiProcessor(
    private val dao: TransactionDao,
    private val aiCategorizer: TransactionCategorizer = GeminiNanoCategorizer(),
    private val keywordCategorizer: InstantKeywordCategorizer = InstantKeywordCategorizer()
) {
    private val mutex = Mutex()

    suspend fun processPending() {
        mutex.withLock {
            dao.getPendingTransactions().forEach { processLocked(it) }
        }
    }

    suspend fun processById(id: Long) {
        mutex.withLock {
            dao.getById(id)?.let { processLocked(it) }
        }
    }

    private suspend fun processLocked(transaction: UpiTransaction) {
        // The row may have been processed by an earlier run while this one was queued.
        if (transaction.aiStatus != AiStatus.PENDING.name || transaction.isManual) return

        val direction = if (transaction.direction == TransactionDirection.DEBIT.name) {
            TransactionDirection.DEBIT
        } else {
            TransactionDirection.CREDIT
        }
        val hint = TransactionTextHints.extractName(transaction.rawInterceptedText, direction)
        val input = CategorizationInput(
            direction = direction,
            merchantOrVpa = hint ?: transaction.vpa,
            rawMessage = transaction.rawInterceptedText
        )

        if (!aiCategorizer.isAvailable()) {
            val fallback = keywordCategorizer.categorize(input)
            dao.update(
                transaction.copy(
                    merchantName = if (direction == TransactionDirection.DEBIT) {
                        fallback.merchantName
                    } else {
                        transaction.merchantName
                    },
                    senderName = if (direction == TransactionDirection.CREDIT) {
                        hint ?: fallback.merchantName ?: transaction.senderName
                    } else {
                        transaction.senderName
                    },
                    category = fallback.category.name,
                    aiStatus = AiStatus.COMPLETED.name,
                    aiInputText = null,
                    aiOutputText = "Gemini Nano unavailable. Keyword categorization: ${fallback.category.name}",
                    aiEngineUsed = UpiTransaction.AI_ENGINE_KEYWORD
                )
            )
            return
        }

        try {
            val result = aiCategorizer.categorize(input)
            if (result == null) {
                markFailed(transaction, "AI returned no result")
                return
            }
            // Never store single-letter garbage like "S": fall back to the regex hint.
            val name = TransactionTextHints.normalizeName(result.merchantName.orEmpty()) ?: hint
            dao.update(
                transaction.copy(
                    merchantName = if (direction == TransactionDirection.DEBIT) {
                        name
                    } else {
                        transaction.merchantName
                    },
                    senderName = if (direction == TransactionDirection.CREDIT) {
                        name
                    } else {
                        transaction.senderName
                    },
                    category = result.category.name,
                    aiStatus = AiStatus.COMPLETED.name,
                    aiInputText = result.inputText,
                    aiOutputText = result.rawOutput,
                    aiEngineUsed = UpiTransaction.AI_ENGINE_GEMINI
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            markFailed(transaction, e.message ?: e::class.java.simpleName)
        }
    }

    private suspend fun markFailed(transaction: UpiTransaction, error: String) {
        dao.update(
            transaction.copy(
                aiStatus = AiStatus.FAILED.name,
                aiOutputText = error,
                aiEngineUsed = UpiTransaction.AI_ENGINE_GEMINI
            )
        )
    }
}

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
