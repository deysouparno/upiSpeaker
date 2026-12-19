package com.example.upispeaker.feature.qr.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The QR standees have their own small database so `:core:database` stays limited to the
 * payment ledger.
 */
@Database(entities = [QrProfileEntity::class], version = 3, exportSchema = false)
abstract class QrDatabase : RoomDatabase() {
    abstract fun qrProfileDao(): QrProfileDao

    companion object {
        @Volatile
        private var INSTANCE: QrDatabase? = null

        /** v1 -> v2: standees gained a card theme; existing rows keep the Pine default. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE qr_profiles ADD COLUMN themeKey TEXT NOT NULL DEFAULT 'PINE'"
                )
            }
        }

        /**
         * v2 -> v3: the matrix can stay classic black independently of the header color.
         * The retired BRONZE theme maps onto its closest successor.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE qr_profiles ADD COLUMN useBlackQrMatrix INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "UPDATE qr_profiles SET themeKey = 'ESPRESSO' WHERE themeKey = 'BRONZE'"
                )
            }
        }

        fun getDatabase(context: Context): QrDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    QrDatabase::class.java,
                    "qr_profiles_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
