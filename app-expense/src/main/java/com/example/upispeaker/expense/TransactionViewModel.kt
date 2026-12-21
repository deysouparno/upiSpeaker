package com.example.upispeaker.expense

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.upispeaker.core.ai.MerchantGraph
import com.example.upispeaker.core.ai.MerchantRuleDatabase
import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.ai.PendingCategorizationProcessor
import com.example.upispeaker.core.ai.categorizationInput
import com.example.upispeaker.core.ai.planUserCorrection
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.CustomCategoryEntity
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.SmsReviewRetention
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.DEDUP_WINDOW_MS
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Expense-tracker state owner: the payment ledger plus the foreground AI categorizer and
 * the learned merchant graph.
 */
class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application)
    private val transactionDao = database.transactionDao()
    private val customCategoryDao = database.customCategoryDao()
    private val smsReviewDao = database.smsReviewDao()
    private val merchantRuleDao = MerchantRuleDatabase.getDatabase(application).merchantRuleDao()
    private val aiProcessor = PendingCategorizationProcessor(transactionDao, merchantRuleDao)

    private val _isCategorizing = MutableStateFlow(false)
    val isCategorizing: StateFlow<Boolean> = _isCategorizing.asStateFlow()

    /**
     * True only while the activity is actually resumed. AICore blocks inference from a
     * background process (BACKGROUND_USE_BLOCKED), so the processor is gated on this
     * instead of merely observing the pending queue.
     */
    private val _isForeground = MutableStateFlow(false)

    val transactions: StateFlow<List<UpiTransaction>> = transactionDao.getAllTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** User-created categories, kept separate from the fixed enum. */
    val customCategories: StateFlow<List<CustomCategoryEntity>> = customCategoryDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Unreviewed SMS candidates, shared by the import screen and the home/history sections. */
    val reviewCandidates: StateFlow<List<SmsReviewEntity>> = smsReviewDao.observePending()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun createCustomCategory(name: String, iconKey: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            customCategoryDao.insert(
                CustomCategoryEntity(name = clean, iconKey = iconKey, isExpense = true)
            )
        }
    }

    fun deleteCustomCategory(category: CustomCategoryEntity) {
        viewModelScope.launch { customCategoryDao.delete(category) }
    }

    init {
        // Unresolved candidates are kept for at most 180 days.
        viewModelScope.launch {
            smsReviewDao.deleteExpired(SmsReviewRetention.cutoff(System.currentTimeMillis()))
        }
        // Every foreground entry drains the queue — even when it looks empty, because
        // rows blocked while backgrounded live in AI_FAILED and must be requeued first.
        viewModelScope.launch {
            _isForeground.collect { foreground ->
                if (foreground) runProcessor()
            }
        }
        // New rows captured while the app is visible are picked up immediately.
        viewModelScope.launch {
            combine(
                _isForeground,
                transactionDao.observePendingAiTransactions()
            ) { foreground, pending ->
                foreground to pending
            }.collect { (foreground, pending) ->
                if (!foreground || pending.isEmpty()) return@collect
                runProcessor()
            }
        }
    }

    /** Called from the activity lifecycle; the only thing that may start AI inference. */
    fun setForeground(foreground: Boolean) {
        _isForeground.value = foreground
    }

    private suspend fun runProcessor() {
        _isCategorizing.value = true
        try {
            aiProcessor.processPending()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Leave the rows queued; the next foreground entry retries them.
        } finally {
            _isCategorizing.value = false
        }
    }

    /** Saves a manually entered transaction (offline cash/UPI log). */
    fun addTransaction(transaction: UpiTransaction) {
        viewModelScope.launch { transactionDao.insert(transaction) }
    }

    /**
     * Confirms a review candidate. It is written as PENDING_AI (never announced - the
     * expense app has no speaker path) and the review row is deleted.
     */
    fun confirmReview(
        candidate: SmsReviewEntity,
        amountText: String,
        direction: TransactionDirection
    ) {
        viewModelScope.launch {
            val amount = SmsTransactionFilter.normalizeAmount(amountText) ?: return@launch
            val existing = candidate.upiRefId?.let { transactionDao.findByUpiRefId(it) }
                ?: transactionDao.findByMessage(candidate.maskedBody)
                ?: transactionDao.findRecentDuplicate(
                    direction = direction.name,
                    amount = amount,
                    timestamp = candidate.capturedAt,
                    windowMs = DEDUP_WINDOW_MS
                )
            if (existing == null) {
                val isDebit = direction == TransactionDirection.DEBIT
                transactionDao.insert(
                    UpiTransaction(
                        appName = candidate.sender,
                        amount = amount,
                        rawInterceptedText = candidate.maskedBody,
                        source = TransactionSource.SMS_IMPORT,
                        rawText = candidate.maskedBody,
                        utrRef = candidate.upiRefId,
                        direction = direction.name,
                        merchantName = if (isDebit) candidate.merchantOrVpa else null,
                        senderName = if (isDebit) null else candidate.merchantOrVpa,
                        vpa = candidate.vpa,
                        upiRefId = candidate.upiRefId,
                        category = TransactionCategory.MONEY_TRANSFER.name,
                        categorizationStatus = CategorizationStatus.PENDING_AI.name,
                        aiEngineUsed = UpiTransaction.AI_ENGINE_PENDING,
                        timestamp = candidate.capturedAt
                    )
                )
            }
            smsReviewDao.deleteById(candidate.id)
        }
    }

    fun confirmSuggestedReview(candidate: SmsReviewEntity) {
        val amount = candidate.suggestedAmount ?: return
        val direction = candidate.suggestedDirection
            ?.let { runCatching { TransactionDirection.valueOf(it) }.getOrNull() }
            ?: return
        confirmReview(candidate, amount, direction)
    }

    fun dismissReview(candidate: SmsReviewEntity) {
        viewModelScope.launch { smsReviewDao.deleteById(candidate.id) }
    }

    /**
     * Inspector action: reset a row to PENDING_AI. The foreground queue observer picks it
     * up immediately and re-runs the AI; if the app is not foreground the row just waits.
     */
    fun rerunAi(transaction: UpiTransaction) {
        viewModelScope.launch {
            transactionDao.update(
                transaction.copy(
                    categorizationStatus = CategorizationStatus.PENDING_AI.name,
                    aiPrompt = null,
                    aiRawOutput = null,
                    aiError = null,
                    aiEngineUsed = UpiTransaction.AI_ENGINE_PENDING
                )
            )
        }
    }

    /**
     * Saves a user-approved merchant name/category and, when [remember] is set, teaches
     * the app by persisting a [MerchantRuleEntity] and applying it to matching rows.
     */
    fun saveManualCategorization(
        transaction: UpiTransaction,
        merchantName: String,
        category: TransactionCategory,
        remember: Boolean
    ) {
        viewModelScope.launch {
            val isDebit = transaction.direction == TransactionDirection.DEBIT.name
            val cleanName = merchantName.trim()

            transactionDao.update(
                transaction.copy(
                    merchantName = if (isDebit) {
                        cleanName.ifBlank { transaction.merchantName }
                    } else {
                        transaction.merchantName
                    },
                    senderName = if (isDebit) {
                        transaction.senderName
                    } else {
                        cleanName.ifBlank { transaction.senderName }
                    },
                    category = category.name,
                    categorizationStatus = CategorizationStatus.MANUAL.name,
                    aiError = null,
                    aiEngineUsed = UpiTransaction.AI_ENGINE_MANUAL
                )
            )

            if (!remember || transaction.isManual || cleanName.isBlank()) return@launch

            // A correction updates the node it disagrees with — matched through VPA, aliases
            // or tokens — instead of stacking another row per spelling.
            val input = transaction.categorizationInput()
            val rules = merchantRuleDao.getAllRules()
            val rule = planUserCorrection(input, cleanName, category, rules) ?: return@launch
            merchantRuleDao.upsertRule(rule)

            // Keep past transactions of the same merchant consistent with the learned rule.
            val graph = MerchantGraph(rules)
            transactionDao.getAllOnce()
                .filter {
                    it.id != transaction.id &&
                        it.categorizationStatus != CategorizationStatus.MANUAL.name &&
                        graph.matches(it.categorizationInput(), rule)
                }
                .forEach { other ->
                    val otherIsDebit = other.direction == TransactionDirection.DEBIT.name
                    transactionDao.update(
                        other.copy(
                            merchantName = if (otherIsDebit) rule.displayName else other.merchantName,
                            senderName = if (otherIsDebit) other.senderName else rule.displayName,
                            category = rule.category.name,
                            categorizationStatus = CategorizationStatus.RULE_MATCHED.name,
                            aiEngineUsed = UpiTransaction.AI_ENGINE_RULE
                        )
                    )
                }
        }
    }

    /** Hides the payment from every UI query; [restoreTransaction] brings it back. */
    fun softDeleteTransaction(id: Long) {
        viewModelScope.launch { transactionDao.softDelete(id, System.currentTimeMillis()) }
    }
    fun restoreTransaction(id: Long) {
        viewModelScope.launch { transactionDao.restore(id) }
    }

    fun updateTransaction(transaction: UpiTransaction) {
        viewModelScope.launch { transactionDao.update(transaction) }
    }
}
