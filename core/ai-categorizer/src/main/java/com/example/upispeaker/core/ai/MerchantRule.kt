package com.example.upispeaker.core.ai

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.example.upispeaker.core.database.TransactionCategory

/**
 * One merchant in the on-device knowledge graph, learned from either a user correction or
 * a stable model verdict.
 *
 * [normalizedKey] is the canonical node. [aliases] holds the other normalized variants
 * (VPA local part, truncated bank name, app spelling) that resolve to the same node, so a
 * merchant is one row instead of one row per spelling. [direction], [hits] and
 * [confidence] let the resolver rank candidates, auto-apply mature entries and keep
 * self-learned ones on probation until they repeat.
 *
 * Only the few nodes retrieved for a specific message are ever rendered into the prompt.
 */
@TypeConverters(MerchantRuleConverters::class)
@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    /** Canonical, lowercased merchant key, e.g. "sbi credi" or "manjushri dey". */
    @PrimaryKey val normalizedKey: String,
    /** Clean, user-approved display name, e.g. "SBI Credit Card". */
    val displayName: String,
    val category: TransactionCategory,
    /** Short cleaned sample of the message, used as a few-shot line in the prompt. */
    val sampleSnippet: String,
    val updatedAt: Long,
    /** Additional normalized variants that resolve to this same merchant. */
    val aliases: List<String> = emptyList(),
    /** [DIRECTION_CREDIT], [DIRECTION_DEBIT] or [DIRECTION_ANY]. */
    val direction: String = DIRECTION_ANY,
    /** Times this node was applied. Ranking, promotion and pruning all read it. */
    val hits: Int = 0,
    /** 1.0 = user-confirmed; lower = self-learned and still proving itself. */
    val confidence: Float = 1.0f,
    /** [SOURCE_USER] or [SOURCE_AI]. User rules are never overwritten by learning. */
    val source: String = SOURCE_USER,
    val lastUsedAt: Long = 0L
) {
    val isUserRule: Boolean get() = source == SOURCE_USER

    /** True when the node has earned the right to bypass the model. */
    val canAutoApply: Boolean
        get() = isUserRule || (hits >= 2 && confidence >= 0.7f)

    companion object {
        const val DIRECTION_ANY = "ANY"
        const val DIRECTION_CREDIT = "CREDIT"
        const val DIRECTION_DEBIT = "DEBIT"
        const val SOURCE_USER = "USER"
        const val SOURCE_AI = "AI"
    }
}

class MerchantRuleConverters {
    @TypeConverter
    fun fromCategory(category: TransactionCategory): String = category.name

    @TypeConverter
    fun toCategory(value: String): TransactionCategory =
        TransactionCategory.entries.firstOrNull { it.name == value }
            ?: TransactionCategory.MISCELLANEOUS

    /** Aliases are normalized keys, which never contain newlines. */
    @TypeConverter
    fun fromAliases(aliases: List<String>): String = aliases.joinToString("\n")

    @TypeConverter
    fun toAliases(value: String): List<String> =
        value.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
}

@Dao
interface MerchantRuleDao {
    /** Whole graph, loaded once per batch and scored in memory. */
    @Query("SELECT * FROM merchant_rules")
    suspend fun getAllRules(): List<MerchantRuleEntity>

    @Upsert
    suspend fun upsertRule(rule: MerchantRuleEntity)

    @Query("UPDATE merchant_rules SET hits = hits + 1, lastUsedAt = :now WHERE normalizedKey = :key")
    suspend fun recordRuleUse(key: String, now: Long)

    /**
     * Self-learned nodes that never matched anything are noise; forgetting them keeps the
     * graph small without touching user-confirmed rules.
     */
    @Query("DELETE FROM merchant_rules WHERE source = 'AI' AND hits = 0 AND updatedAt < :cutoff")
    suspend fun deleteStaleAiRules(cutoff: Long): Int
}
