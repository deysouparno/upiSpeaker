package com.example.upispeaker.expense

import android.content.Context
import com.example.upispeaker.core.ai.InstantKeywordCategorizer
import com.example.upispeaker.core.ai.MerchantGraph
import com.example.upispeaker.core.ai.MerchantRuleDatabase
import com.example.upispeaker.core.ai.categorizationInput
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.UpiCaptureListener

/**
 * `:app-expense`'s half of the capture pipeline: the enrichment that used to run inside
 * the notification service.
 *
 * A learned merchant answers immediately; otherwise the row gets an instant keyword
 * category and stays PENDING_AI for [PendingCategorizationProcessor] to finish while the
 * app is in the foreground.
 */
class ExpenseCaptureListener(context: Context) : UpiCaptureListener {

    private val appContext = context.applicationContext
    private val keywordCategorizer = InstantKeywordCategorizer()

    override suspend fun onUpiTransactionCaptured(transaction: UpiTransaction, isNew: Boolean) {
        if (!isNew) return

        val dao = AppDatabase.getDatabase(appContext).transactionDao()
        val ruleDao = MerchantRuleDatabase.getDatabase(appContext).merchantRuleDao()

        val input = transaction.categorizationInput()
        // The graph resolves VPAs, aliases and token matches, not just one exact key.
        val learned = MerchantGraph(ruleDao.getAllRules()).resolve(input)

        // No learned merchant: give the row an immediate keyword category and queue it for AI.
        val keyword = if (learned == null) keywordCategorizer.categorize(input) else null
        val isDebit = transaction.direction == TransactionDirection.DEBIT.name

        dao.update(
            transaction.copy(
                merchantName = if (isDebit) {
                    learned?.displayName ?: keyword?.merchantName ?: transaction.merchantName
                } else {
                    transaction.merchantName
                },
                senderName = if (isDebit) {
                    transaction.senderName
                } else {
                    learned?.displayName ?: keyword?.merchantName ?: transaction.senderName
                },
                category = learned?.category?.name
                    ?: keyword?.category?.name
                    ?: transaction.category,
                categorizationStatus = if (learned != null) {
                    CategorizationStatus.RULE_MATCHED.name
                } else {
                    CategorizationStatus.PENDING_AI.name
                },
                aiEngineUsed = if (learned != null) {
                    UpiTransaction.AI_ENGINE_RULE
                } else {
                    UpiTransaction.AI_ENGINE_KEYWORD
                }
            )
        )

        // Track usage so a node can earn auto-apply and outrank weaker candidates.
        learned?.let { ruleDao.recordRuleUse(it.normalizedKey, System.currentTimeMillis()) }
    }
}
