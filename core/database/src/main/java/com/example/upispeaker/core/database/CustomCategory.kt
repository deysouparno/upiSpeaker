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
 * A user-created category, kept in its own table.
 *
 * It is intentionally never merged into [TransactionCategory]: that enum is what the SMS
 * parser, the AI prompt and the month grouping understand, so a custom name must never
 * leak into them. A transaction points at a custom category through
 * [UpiTransaction.customCategoryName] while its [UpiTransaction.category] stays a valid
 * fixed value (MISCELLANEOUS).
 */
@Entity(
    tableName = "custom_categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class CustomCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Key resolved by `customCategoryIcon()` in `:core:ui`. */
    val iconKey: String,
    /** True for spend categories; false for income categories. */
    val isExpense: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface CustomCategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<CustomCategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CustomCategoryEntity): Long

    @Delete
    suspend fun delete(category: CustomCategoryEntity)
}
