package com.example.upispeaker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: UpiTransaction): Long

    @Update
    suspend fun update(transaction: UpiTransaction)

    @Query("SELECT * FROM upi_transactions ORDER BY timestamp DESC")
    fun getAllTransactions(): Flow<List<UpiTransaction>>

    /** One-shot snapshot, used to propagate a learned rule to matching rows. */
    @Query("SELECT * FROM upi_transactions")
    suspend fun getAllOnce(): List<UpiTransaction>

    @Query("SELECT * FROM upi_transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UpiTransaction?

    @Query("SELECT COUNT(*) FROM upi_transactions WHERE rawInterceptedText = :text")
    suspend fun countByMessage(text: String): Int

    @Query("SELECT * FROM upi_transactions WHERE rawInterceptedText = :text LIMIT 1")
    suspend fun findByMessage(text: String): UpiTransaction?

    @Query("SELECT * FROM upi_transactions WHERE upiRefId = :upiRefId LIMIT 1")
    suspend fun findByUpiRefId(upiRefId: String): UpiTransaction?

    @Query(
        "SELECT * FROM upi_transactions " +
            "WHERE direction = :direction AND amount = :amount AND ABS(timestamp - :timestamp) <= :windowMs " +
            "ORDER BY ABS(timestamp - :timestamp) LIMIT 1"
    )
    suspend fun findRecentDuplicate(
        direction: String,
        amount: String,
        timestamp: Long,
        windowMs: Long
    ): UpiTransaction?

    @Query(
        "SELECT * FROM upi_transactions " +
            "WHERE categorizationStatus = 'PENDING_AI' AND isManual = 0 " +
            "ORDER BY timestamp ASC"
    )
    suspend fun getPendingAiTransactions(): List<UpiTransaction>

    /**
     * Rows that previously failed only because AICore was asked while the app was not in
     * the foreground must be retried the next time the app is actually visible.
     */
    @Query(
        "UPDATE upi_transactions " +
            "SET categorizationStatus = 'PENDING_AI', aiError = NULL, aiEngineUsed = 'Pending' " +
            "WHERE categorizationStatus = 'AI_FAILED' " +
            "AND (aiError LIKE '%background%' OR aiError LIKE '%not_available%' " +
            "OR aiError LIKE '%errorCode=8 %')"
    )
    suspend fun requeueBackgroundBlockedFailures()

    /** Emits whenever a row enters/leaves PENDING_AI, so the foreground processor reacts live. */
    @Query(
        "SELECT * FROM upi_transactions " +
            "WHERE categorizationStatus = 'PENDING_AI' AND isManual = 0 " +
            "ORDER BY timestamp ASC"
    )
    fun observePendingAiTransactions(): Flow<List<UpiTransaction>>

    @Query("DELETE FROM upi_transactions")
    suspend fun clearAll()
}
