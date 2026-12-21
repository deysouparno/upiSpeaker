package com.example.upispeaker.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test for the crash caused by changing the v10 schema in place:
 * a v10 database with duplicate review rows must upgrade to v11, collapse the
 * duplicates and gain the unique (sender, maskedBody) index.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "migration-10-11-test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun migration10To11_collapsesDuplicatesAndAddsTheUniqueIndex() = runBlocking {
        createLegacyV10Database()

        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(MIGRATION_10_11)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = database.smsReviewDao()
            assertEquals(1, dao.getAllPending().size)

            // The unique index is live: a second identical row is ignored.
            dao.insert(
                SmsReviewEntity(
                    sender = "HDFCBK",
                    maskedBody = "Rs 500 debited from a/c XXXX",
                    reason = "MISSING_DIRECTION",
                    capturedAt = 2_000L
                )
            )
            assertEquals(1, dao.getAllPending().size)
        } finally {
            database.close()
        }
    }

    private fun createLegacyV10Database() {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        // Exactly the v11 schema minus index_sms_review_queue_sender_maskedBody.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `upi_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `appName` TEXT NOT NULL, `sourceApp` TEXT, `amount` TEXT NOT NULL, `rawInterceptedText` TEXT NOT NULL, `source` TEXT NOT NULL DEFAULT 'MANUAL_ENTRY', `rawText` TEXT, `secondaryRawText` TEXT, `utrRef` TEXT, `isMerged` INTEGER NOT NULL DEFAULT 0, `isEdited` INTEGER NOT NULL DEFAULT 0, `isDeleted` INTEGER NOT NULL DEFAULT 0, `deletedAt` INTEGER, `direction` TEXT NOT NULL, `merchantName` TEXT, `vpa` TEXT, `upiRefId` TEXT, `category` TEXT NOT NULL, `categorySource` TEXT NOT NULL DEFAULT 'FIXED', `customCategoryName` TEXT, `categorizationStatus` TEXT NOT NULL, `aiPrompt` TEXT, `aiRawOutput` TEXT, `aiError` TEXT, `aiEngineUsed` TEXT NOT NULL, `isManual` INTEGER NOT NULL DEFAULT 0, `senderName` TEXT, `timestamp` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `isExpense` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_categories_name` ON `custom_categories` (`name`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sms_review_queue` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sender` TEXT NOT NULL, `maskedBody` TEXT NOT NULL, `suggestedAmount` TEXT, `suggestedDirection` TEXT, `reason` TEXT NOT NULL, `upiRefId` TEXT, `vpa` TEXT, `merchantOrVpa` TEXT, `capturedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sms_review_queue_capturedAt` ON `sms_review_queue` (`capturedAt`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sms_sender_rules` (`sender` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`sender`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'c201f0ca0ff26ab58896f33e0fa47fcb')"
        )
        // Two identical pending rows from before the unique index existed.
        db.execSQL(
            "INSERT INTO sms_review_queue (sender, maskedBody, reason, capturedAt) " +
                "VALUES ('HDFCBK', 'Rs 500 debited from a/c XXXX', 'MISSING_DIRECTION', 1000)"
        )
        db.execSQL(
            "INSERT INTO sms_review_queue (sender, maskedBody, reason, capturedAt) " +
                "VALUES ('HDFCBK', 'Rs 500 debited from a/c XXXX', 'MISSING_DIRECTION', 1001)"
        )
        db.version = 10
        db.close()
        assertTrue(file.exists())
    }
}
