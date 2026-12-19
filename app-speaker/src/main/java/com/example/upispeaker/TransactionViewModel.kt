package com.example.upispeaker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CustomCategoryEntity
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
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
     * Saves a transaction picked from the SMS inbox and reports its row id. If the same
     * message was already captured by the notification listener, the existing row is
     * reused so the user can't create a duplicate by importing it.
     */
    fun importTransaction(transaction: UpiTransaction, onReady: (Long) -> Unit) {
        viewModelScope.launch {
            val existing = transactionDao.findByMessage(transaction.rawInterceptedText)
            val id = existing?.id ?: transactionDao.insert(transaction)
            onReady(id)
        }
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
