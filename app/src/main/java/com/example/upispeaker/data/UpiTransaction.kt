package com.example.upispeaker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "upi_transactions")
data class UpiTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appName: String,
    val amount: String,
    val rawMessage: String,
    val timestamp: Long = System.currentTimeMillis()
)