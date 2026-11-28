package com.example.upispeaker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: UpiTransaction)

    @Query("SELECT * FROM upi_transactions ORDER BY timestamp DESC")
    fun getAllTransactions(): Flow<List<UpiTransaction>>

    @Query("SELECT COUNT(*) FROM upi_transactions WHERE rawMessage = :rawMessage")
    suspend fun countByMessage(rawMessage: String): Int

    @Query("DELETE FROM upi_transactions")
    suspend fun clearAll()
}