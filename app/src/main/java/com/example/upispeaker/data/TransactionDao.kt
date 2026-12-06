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

    @Query("SELECT COUNT(*) FROM upi_transactions WHERE rawMessage = :rawMessage")
    suspend fun countByMessage(rawMessage: String): Int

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
            "WHERE aiStatus = 'PENDING' AND direction = 'DEBIT' " +
            "ORDER BY timestamp DESC LIMIT 25"
    )
    suspend fun getPendingTransactions(): List<UpiTransaction>

    @Query("DELETE FROM upi_transactions")
    suspend fun clearAll()
}
