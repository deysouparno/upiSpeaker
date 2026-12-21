package com.example.upispeaker.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The shared payment ledger.
 *
 * Only the payment rows live here: AI learning tables (merchant rules) belong to
 * `:core:ai-categorizer`, so `:app-speaker` never carries them.
 */
@Database(
    entities = [
        UpiTransaction::class,
        CustomCategoryEntity::class,
        SmsReviewEntity::class,
        SmsSenderRuleEntity::class
    ],
    version = 11,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao

    abstract fun customCategoryDao(): CustomCategoryDao

    abstract fun smsReviewDao(): SmsReviewDao

    abstract fun smsSenderRuleDao(): SmsSenderRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "upi_speaker_db"
                )
                    // Never destructive: user transactions must survive upgrades.
                    .addMigrations(
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
