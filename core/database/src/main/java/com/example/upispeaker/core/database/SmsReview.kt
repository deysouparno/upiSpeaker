package com.example.upispeaker.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One captured SMS notification that the strict parser would not auto-add.
 *
 * Only the masked body is stored - never the raw notification text - and the row is
 * deleted as soon as it is confirmed, dismissed or expires.
 */
@Entity(
    tableName = "sms_review_queue",
    indices = [
        Index(value = ["capturedAt"]),
        Index(value = ["sender", "maskedBody"], unique = true)
    ]
)
data class SmsReviewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Bank sender label, e.g. "HDFCBK". */
    val sender: String,
    /** Account numbers already masked; the only text kept on device. */
    val maskedBody: String,
    val suggestedAmount: String? = null,
    /** "CREDIT", "DEBIT" or null when the parser could not decide. */
    val suggestedDirection: String? = null,
    /** One of the parser's [SmsReviewReason] names. */
    val reason: String,
    val upiRefId: String? = null,
    val vpa: String? = null,
    val merchantOrVpa: String? = null,
    val capturedAt: Long = System.currentTimeMillis()
)

/** Unresolved review candidates expire after 180 days. */
object SmsReviewRetention {
    const val MAX_AGE_DAYS = 180
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun cutoff(now: Long): Long = now - MAX_AGE_DAYS * DAY_MS

    fun isExpired(capturedAt: Long, now: Long): Boolean = capturedAt < cutoff(now)
}

@Dao
interface SmsReviewDao {
    @Query("SELECT * FROM sms_review_queue ORDER BY capturedAt DESC")
    fun observePending(): Flow<List<SmsReviewEntity>>

    @Query("SELECT * FROM sms_review_queue ORDER BY capturedAt DESC")
    suspend fun getAllPending(): List<SmsReviewEntity>

    @Query("SELECT * FROM sms_review_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SmsReviewEntity?

    @Query(
        "SELECT COUNT(*) FROM sms_review_queue WHERE sender = :sender AND maskedBody = :maskedBody"
    )
    suspend fun countDuplicate(sender: String, maskedBody: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(candidate: SmsReviewEntity): Long

    @Query("DELETE FROM sms_review_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Delete
    suspend fun delete(candidate: SmsReviewEntity)

    /** Removes unresolved candidates older than the retention cutoff. */
    @Query("DELETE FROM sms_review_queue WHERE capturedAt < :cutoff")
    suspend fun deleteExpired(cutoff: Long): Int

    @Query("DELETE FROM sms_review_queue")
    suspend fun clear()
}

/**
 * A sender-specific format the user explicitly chose to remember after confirming a
 * review candidate. It can only influence candidate detection - never amount,
 * direction, OTP/failure, balance or dedup checks.
 */
@Entity(tableName = "sms_sender_rules")
data class SmsSenderRuleEntity(
    @PrimaryKey val sender: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface SmsSenderRuleDao {
    @Query("SELECT * FROM sms_sender_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SmsSenderRuleEntity>>

    @Query("SELECT sender FROM sms_sender_rules")
    suspend fun allSenders(): List<String>

    @Query("SELECT COUNT(*) FROM sms_sender_rules WHERE sender = :sender")
    suspend fun countForSender(sender: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: SmsSenderRuleEntity)

    @Delete
    suspend fun delete(rule: SmsSenderRuleEntity)

    @Query("DELETE FROM sms_sender_rules WHERE sender = :sender")
    suspend fun deleteBySender(sender: String)
}
