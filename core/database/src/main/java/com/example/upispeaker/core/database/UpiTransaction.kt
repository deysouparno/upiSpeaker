package com.example.upispeaker.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class TransactionDirection { CREDIT, DEBIT }

/** Where a row came from. Manual rows are the only ones the user typed in. */
enum class TransactionSource { UPI_NOTIFICATION, SMS_IMPORT, MANUAL_ENTRY }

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

/**
 * Where a transaction sits in the categorization pipeline.
 *
 * [PENDING_AI] rows are the only ones the foreground processor picks up, and
 * [AI_FAILED] rows are deliberately excluded so a failing prompt can never
 * re-queue itself on every app launch.
 */
enum class CategorizationStatus { PENDING_AI, AI_DONE, RULE_MATCHED, MANUAL, AI_FAILED }

@Entity(tableName = "upi_transactions")
data class UpiTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appName: String,
    /** UPI app name for CREDIT notifications (Paytm/PhonePe/GPay); null for bank SMS debits. */
    val sourceApp: String? = null,
    val amount: String,
    /** The exact notification/SMS text captured in the background, before any AI processing. */
    val rawInterceptedText: String,
    /** Where the row originally came from; manual rows are the only ones the user typed. */
    @ColumnInfo(defaultValue = "MANUAL_ENTRY") val source: TransactionSource =
        TransactionSource.MANUAL_ENTRY,
    /** Untouched original notification text, or the masked SMS body. */
    val rawText: String? = null,
    /** The UPI notification text when it merged into an existing row. */
    val secondaryRawText: String? = null,
    /** UPI reference number, used for cross-source matching. */
    val utrRef: String? = null,
    @ColumnInfo(defaultValue = "0") val isMerged: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isEdited: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val direction: String = TransactionDirection.CREDIT.name,
    val merchantName: String? = null,
    val vpa: String? = null,
    val upiRefId: String? = null,
    val category: String = TransactionCategory.MONEY_TRANSFER.name,
    /** [CATEGORY_SOURCE_FIXED] = [category] enum value; [CATEGORY_SOURCE_CUSTOM] = [customCategoryName]. */
    @ColumnInfo(defaultValue = "FIXED") val categorySource: String = CATEGORY_SOURCE_FIXED,
    /** User-defined category name; deliberately never mixed into [TransactionCategory]. */
    val customCategoryName: String? = null,
    val categorizationStatus: String = CategorizationStatus.PENDING_AI.name,
    /** Exact sanitized prompt/message passed into the AI model. */
    val aiPrompt: String? = null,
    /** Exact raw structured output returned by the AI model. */
    val aiRawOutput: String? = null,
    /** Failure details when the model call throws, kept separate from [aiRawOutput]. */
    val aiError: String? = null,
    val aiEngineUsed: String = AI_ENGINE_PENDING,
    @ColumnInfo(defaultValue = "0") val isManual: Boolean = false,
    val senderName: String? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        const val AI_ENGINE_PENDING = "Pending"
        const val AI_ENGINE_GEMINI = "Gemini Nano (On-Device)"
        const val AI_ENGINE_KEYWORD = "Keyword (On-Device Fallback)"
        const val AI_ENGINE_RULE = "Learned Rule (On-Device)"
        const val AI_ENGINE_MANUAL = "Manual Correction"

        /** :app-speaker has no categorizer: rows are complete when captured or imported. */
        const val AI_ENGINE_SPEAKER = "UPI Speaker (offline)"

        /** [category] holds one of the fixed [TransactionCategory] values. */
        const val CATEGORY_SOURCE_FIXED = "FIXED"

        /** [customCategoryName] holds the user-created category; [category] stays MISCELLANEOUS. */
        const val CATEGORY_SOURCE_CUSTOM = "CUSTOM"
    }
}

fun UpiTransaction.yearMonth(zone: ZoneId = ZoneId.systemDefault()): YearMonth =
    YearMonth.from(Instant.ofEpochMilli(timestamp).atZone(zone))

fun UpiTransaction.localDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
