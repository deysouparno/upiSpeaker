package com.example.upispeaker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class TransactionDirection { CREDIT, DEBIT }

enum class TransactionCategory {
    MONEY_TRANSFER,
    INSURANCE,
    BILL_PAYMENTS,
    FOOD,
    SHOPPING,
    GROCERIES,
    FUEL,
    MISCELLANEOUS,
    ENTERTAINMENT,
    INVESTMENT,
    BUSINESS_EXPENSE,
    CASHBACK,
    SERVICES,
    TRAVEL;

    val displayName: String
        get() = when (this) {
            MONEY_TRANSFER -> "Money Transfer"
            INSURANCE -> "Insurance"
            BILL_PAYMENTS -> "Bill Payments"
            FOOD -> "Food"
            SHOPPING -> "Shopping"
            GROCERIES -> "Groceries"
            FUEL -> "Fuel"
            MISCELLANEOUS -> "Miscellaneous"
            ENTERTAINMENT -> "Entertainment"
            INVESTMENT -> "Investment"
            BUSINESS_EXPENSE -> "Business Expense"
            CASHBACK -> "Cashback"
            SERVICES -> "Services"
            TRAVEL -> "Travel"
        }
}

enum class AiStatus { PENDING, COMPLETED, FAILED }

@Entity(tableName = "upi_transactions")
data class UpiTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appName: String,
    val amount: String,
    /** The exact notification/SMS text captured in the background, before any AI processing. */
    val rawInterceptedText: String,
    val direction: String = TransactionDirection.CREDIT.name,
    val merchantName: String? = null,
    val vpa: String? = null,
    val upiRefId: String? = null,
    val category: String = TransactionCategory.MONEY_TRANSFER.name,
    val aiStatus: String = AiStatus.PENDING.name,
    /** Exact sanitized prompt/message passed into the AI model. */
    val aiInputText: String? = null,
    /** Exact raw structured output returned by the AI model (or the error, when failed). */
    val aiOutputText: String? = null,
    val aiEngineUsed: String = AI_ENGINE_PENDING,
    @ColumnInfo(defaultValue = "0") val isManual: Boolean = false,
    val senderName: String? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        const val AI_ENGINE_PENDING = "Pending"
        const val AI_ENGINE_GEMINI = "Gemini Nano (On-Device)"
        const val AI_ENGINE_KEYWORD = "Keyword (On-Device Fallback)"
    }
}

fun UpiTransaction.yearMonth(zone: ZoneId = ZoneId.systemDefault()): YearMonth =
    YearMonth.from(Instant.ofEpochMilli(timestamp).atZone(zone))

fun UpiTransaction.localDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
