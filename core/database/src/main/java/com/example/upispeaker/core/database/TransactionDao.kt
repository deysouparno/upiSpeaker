package com.example.upispeaker.core.database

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

    @Query("SELECT * FROM upi_transactions WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun getAllTransactions(): Flow<List<UpiTransaction>>

    /** One-shot snapshot, used to propagate a learned rule to matching rows. */
    @Query("SELECT * FROM upi_transactions WHERE isDeleted = 0")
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
            "WHERE categorizationStatus = 'PENDING_AI' AND isManual = 0 AND isDeleted = 0 " +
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
            "WHERE categorizationStatus = 'PENDING_AI' AND isManual = 0 AND isDeleted = 0 " +
            "ORDER BY timestamp ASC"
    )
    fun observePendingAiTransactions(): Flow<List<UpiTransaction>>

    // --- Soft delete / restore -------------------------------------------------

    /** Hides the row from every UI query while keeping it for dedupe and undo. */
    @Query("UPDATE upi_transactions SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE upi_transactions SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)

    // --- Cross-source matching -------------------------------------------------

    /**
     * Deliberately ignores [isDeleted]: a row the user removed must still block the same
     * payment from being re-imported from a notification.
     */
    @Query("SELECT * FROM upi_transactions WHERE utrRef = :utrRef ORDER BY timestamp DESC LIMIT 1")
    suspend fun findByUtr(utrRef: String): UpiTransaction?

    /**
     * A live, unmerged row of the opposite source with the same amount inside the window.
     * When several rows share the amount, the one closest to [referenceTime] wins.
     */
    @Query(
        "SELECT * FROM upi_transactions " +
            "WHERE direction = :direction AND amount = :amount " +
            "AND timestamp BETWEEN :minTime AND :maxTime " +
            "AND source = :source AND isMerged = 0 AND isDeleted = 0 " +
            "ORDER BY ABS(timestamp - :referenceTime) LIMIT 1"
    )
    suspend fun findMergeCandidate(
        direction: String,
        amount: String,
        minTime: Long,
        maxTime: Long,
        source: String,
        referenceTime: Long
    ): UpiTransaction?

    @Query("DELETE FROM upi_transactions")
    suspend fun clearAll()
}
