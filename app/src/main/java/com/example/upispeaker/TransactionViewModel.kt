package com.example.upispeaker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.upispeaker.data.AiStatus
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).transactionDao()
    private val aiCategorizer: TransactionCategorizer = GeminiNanoCategorizer()

    private val _isCategorizing = MutableStateFlow(false)
    val isCategorizing: StateFlow<Boolean> = _isCategorizing.asStateFlow()

    val transactions: StateFlow<List<UpiTransaction>> = dao.getAllTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Saves a manually entered transaction (offline cash/UPI log). */
    fun addTransaction(transaction: UpiTransaction) {
        viewModelScope.launch { dao.insert(transaction) }
    }

    /** Manual category reassignment from the category detail sheet. */
    fun updateCategory(transaction: UpiTransaction, category: TransactionCategory) {
        viewModelScope.launch {
            dao.update(
                transaction.copy(
                    category = category.name,
                    aiStatus = AiStatus.COMPLETED.name
                )
            )
        }
    }

    /**
     * Refines PENDING transactions with Gemini Nano. Must run in the foreground
     * (AICore blocks inference from background notification listeners).
     */
    fun processPendingTransactions() {
        if (_isCategorizing.value) return
        viewModelScope.launch {
            _isCategorizing.value = true
            try {
                if (!aiCategorizer.isAvailable()) return@launch

                dao.getPendingTransactions().forEach { transaction ->
                    val result = aiCategorizer.categorize(
                        CategorizationInput(
                            direction = if (transaction.direction == TransactionDirection.DEBIT.name) {
                                TransactionDirection.DEBIT
                            } else {
                                TransactionDirection.CREDIT
                            },
                            merchantOrVpa = transaction.vpa ?: transaction.merchantName,
                            rawMessage = transaction.rawMessage
                        )
                    )

                    dao.update(
                        if (result != null) {
                            transaction.copy(
                                merchantName = result.merchantName ?: transaction.merchantName,
                                category = result.category.name,
                                aiStatus = AiStatus.COMPLETED.name
                            )
                        } else {
                            transaction.copy(aiStatus = AiStatus.FALLBACK.name)
                        }
                    )
                }
            } finally {
                _isCategorizing.value = false
            }
        }
    }
}
