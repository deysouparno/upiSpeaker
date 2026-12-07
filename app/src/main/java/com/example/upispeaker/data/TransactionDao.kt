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

    @Query("SELECT * FROM upi_transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UpiTransaction?

    @Query("SELECT COUNT(*) FROM upi_transactions WHERE rawInterceptedText = :text")
    suspend fun countByMessage(text: String): Int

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
            "WHERE aiStatus = 'PENDING' AND isManual = 0 " +
            "ORDER BY timestamp DESC"
    )
    suspend fun getPendingTransactions(): List<UpiTransaction>

    /** Emits whenever a row enters/leaves PENDING, so the foreground processor reacts live. */
    @Query(
        "SELECT * FROM upi_transactions " +
            "WHERE aiStatus = 'PENDING' AND isManual = 0 " +
            "ORDER BY timestamp DESC"
    )
    fun observePendingTransactions(): Flow<List<UpiTransaction>>

    @Query("DELETE FROM upi_transactions")
    suspend fun clearAll()
}
