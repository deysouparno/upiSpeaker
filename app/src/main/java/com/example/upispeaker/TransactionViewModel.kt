package com.example.upispeaker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.upispeaker.data.AiStatus
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.UpiTransaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).transactionDao()
    private val aiProcessor = ForegroundAiProcessor(dao)

    private val _isCategorizing = MutableStateFlow(false)
    val isCategorizing: StateFlow<Boolean> = _isCategorizing.asStateFlow()

    val transactions: StateFlow<List<UpiTransaction>> = dao.getAllTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        // Reactively process PENDING rows while the app is open (foreground only).
        viewModelScope.launch {
            dao.observePendingTransactions().collect { pending ->
                if (pending.isEmpty()) return@collect
                _isCategorizing.value = true
                try {
                    aiProcessor.processPending()
                } finally {
                    _isCategorizing.value = false
                }
            }
        }
    }

    /** Saves a manually entered transaction (offline cash/UPI log). */
    fun addTransaction(transaction: UpiTransaction) {
        viewModelScope.launch { dao.insert(transaction) }
    }

    /** Manual category reassignment from the category detail sheet or AI inspector. */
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

    /** Processes every PENDING transaction with on-device AI. Foreground only. */
    fun processPendingTransactions() {
        viewModelScope.launch {
            _isCategorizing.value = true
            try {
                aiProcessor.processPending()
            } finally {
                _isCategorizing.value = false
            }
        }
    }

    /** Inspector action: reset a row to PENDING and re-run the AI on it immediately. */
    fun rerunAi(transaction: UpiTransaction) {
        viewModelScope.launch {
            dao.update(
                transaction.copy(
                    aiStatus = AiStatus.PENDING.name,
                    aiInputText = null,
                    aiOutputText = null,
                    aiEngineUsed = UpiTransaction.AI_ENGINE_PENDING
                )
            )
            _isCategorizing.value = true
            try {
                aiProcessor.processById(transaction.id)
            } finally {
                _isCategorizing.value = false
            }
        }
    }
}
