package com.example.upispeaker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CustomCategoryEntity
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.SmsReviewRetention
import com.example.upispeaker.core.database.SmsSenderRuleEntity
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.sms.SmsImportResult
import com.example.upispeaker.sms.SmsLedgerGateway
import com.example.upispeaker.sms.SmsPasteActions
import com.example.upispeaker.sms.SmsPasteDraft
import com.example.upispeaker.sms.SmsReviewActions
import com.example.upispeaker.sms.SmsReviewGateway
import com.example.upispeaker.sms.SmsRuleGateway
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Ledger owner for `:app-speaker`.
 *
 * No AI and no categorization queue: this app only captures, speaks and stores payments.
 * The merchant-categorization state lives in `:app-expense`.
 */
class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application)
    private val transactionDao = database.transactionDao()
    private val customCategoryDao = database.customCategoryDao()
    private val smsReviewDao = database.smsReviewDao()
    private val smsSenderRuleDao = database.smsSenderRuleDao()

    private val smsLedgerGateway = object : SmsLedgerGateway {
        override suspend fun findExisting(
            upiRefId: String?,
            direction: TransactionDirection,
            amount: String,
            timestamp: Long,
            maskedMessage: String
        ): UpiTransaction? =
            upiRefId?.let { transactionDao.findByUpiRefId(it) }
                ?: transactionDao.findByMessage(maskedMessage)
                ?: transactionDao.findRecentDuplicate(
                    direction = direction.name,
                    amount = amount,
                    timestamp = timestamp,
                    windowMs = com.example.upispeaker.core.txinterceptor.DEDUP_WINDOW_MS
                )

        override suspend fun insert(transaction: UpiTransaction): Long =
            transactionDao.insert(transaction)
    }

    private val smsReviewActions = SmsReviewActions(
        ledger = smsLedgerGateway,
        review = object : SmsReviewGateway {
            override suspend fun delete(candidateId: Long) = smsReviewDao.deleteById(candidateId)
        },
        rules = object : SmsRuleGateway {
            override suspend fun remember(sender: String) {
                smsSenderRuleDao.insert(SmsSenderRuleEntity(sender = sender))
            }
        }
    )

    private val smsPasteActions = SmsPasteActions(smsLedgerGateway)

    init {
        // Unresolved candidates are kept for at most 180 days.
        viewModelScope.launch {
            smsReviewDao.deleteExpired(SmsReviewRetention.cutoff(System.currentTimeMillis()))
        }
    }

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

    /**
     * The single persisted source of unresolved SMS review candidates. Home, History and
     * the import screen all render this same flow, so resolving one updates all of them.
     */
    val reviewCandidates: StateFlow<List<SmsReviewEntity>> = smsReviewDao.observePending()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Sender-specific formats the user explicitly chose to remember. */
    val learnedSmsRules: StateFlow<List<SmsSenderRuleEntity>> = smsSenderRuleDao.observeAll()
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

    /** Saves a manually entered transaction (offline cash/UPI log). */
    fun addTransaction(transaction: UpiTransaction) {
        viewModelScope.launch { transactionDao.insert(transaction) }
    }

    /**
     * Confirms one review candidate. This writes straight to the ledger: it never goes
     * through the capture listener, so a review import is never announced.
     */
    fun confirmReview(
        candidate: SmsReviewEntity,
        amountText: String,
        direction: TransactionDirection,
        rememberSender: Boolean,
        onResult: (SmsImportResult) -> Unit
    ) {
        viewModelScope.launch {
            onResult(
                smsReviewActions.confirm(
                    candidate = candidate,
                    amountText = amountText,
                    direction = direction,
                    rememberSender = rememberSender
                )
            )
        }
    }

    /** One-tap confirm for the compact Home/History section, using the parser's values. */
    fun confirmSuggestedReview(candidate: SmsReviewEntity) {
        val amount = candidate.suggestedAmount ?: return
        val direction = candidate.suggestedDirection
            ?.let { runCatching { TransactionDirection.valueOf(it) }.getOrNull() }
            ?: return
        confirmReview(candidate, amount, direction, rememberSender = false) {}
    }

    /** Dismissing deletes the candidate; it is never kept as an archive. */
    fun dismissReview(candidate: SmsReviewEntity) {
        viewModelScope.launch { smsReviewActions.dismiss(candidate) }
    }

    fun rememberSender(sender: String) {
        if (sender.isBlank()) return
        viewModelScope.launch { smsSenderRuleDao.insert(SmsSenderRuleEntity(sender = sender)) }
    }

    fun deleteLearnedRule(rule: SmsSenderRuleEntity) {
        viewModelScope.launch { smsSenderRuleDao.delete(rule) }
    }

    /**
     * Saves a manually pasted SMS. Duplicate check happens before the insert, and the
     * insert bypasses the capture listener so paste imports never speak.
     */
    fun addPastedSms(draft: SmsPasteDraft, onResult: (SmsImportResult) -> Unit) {
        viewModelScope.launch { onResult(smsPasteActions.add(draft)) }
    }

    fun clearAll() {
        viewModelScope.launch { transactionDao.clearAll() }
    }

    fun updateTransaction(transaction: UpiTransaction) {
        viewModelScope.launch { transactionDao.update(transaction) }
    }

    /** Hides the payment from every UI query; [restoreTransaction] brings it back. */
    fun softDeleteTransaction(id: Long) {
        viewModelScope.launch { transactionDao.softDelete(id, System.currentTimeMillis()) }
    }

    fun restoreTransaction(id: Long) {
        viewModelScope.launch { transactionDao.restore(id) }
    }

    /**
     * Escape hatch for the rare same-amount race: detach the merged notification and keep
     * it as its own payment row.
     */
    fun splitMergedTransaction(transaction: UpiTransaction) {
        val secondary = transaction.secondaryRawText ?: return
        viewModelScope.launch {
            transactionDao.update(transaction.copy(isMerged = false, secondaryRawText = null))
            transactionDao.insert(
                transaction.copy(
                    id = 0,
                    rawInterceptedText = secondary,
                    rawText = secondary,
                    secondaryRawText = null,
                    isMerged = false,
                    utrRef = null,
                    upiRefId = null,
                    source = TransactionSource.UPI_NOTIFICATION
                )
            )
        }
    }
}
