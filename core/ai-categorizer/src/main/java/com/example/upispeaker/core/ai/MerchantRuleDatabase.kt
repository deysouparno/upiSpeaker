package com.example.upispeaker.core.ai

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Learned merchant knowledge.
 *
 * It lives in its own database (owned by this AI module) instead of the shared payment
 * ledger, so `:app-speaker` - which never depends on this module - does not carry any
 * AI learning tables.
 */
@Database(entities = [MerchantRuleEntity::class], version = 1, exportSchema = false)
@TypeConverters(MerchantRuleConverters::class)
abstract class MerchantRuleDatabase : RoomDatabase() {
    abstract fun merchantRuleDao(): MerchantRuleDao

    companion object {
        @Volatile
        private var INSTANCE: MerchantRuleDatabase? = null

        fun getDatabase(context: Context): MerchantRuleDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MerchantRuleDatabase::class.java,
                    "merchant_rules_db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
