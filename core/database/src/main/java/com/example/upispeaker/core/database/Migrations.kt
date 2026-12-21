package com.example.upispeaker.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v4 -> v5: introduces the learned-rule table and the foreground AI pipeline fields.
 *
 * Existing rows are preserved. The three AI columns are renamed rather than duplicated
 * so the inspector keeps a single source of truth, and their data carries over.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Rename the AI telemetry columns instead of adding duplicates.
        db.execSQL("ALTER TABLE upi_transactions RENAME COLUMN aiInputText TO aiPrompt")
        db.execSQL("ALTER TABLE upi_transactions RENAME COLUMN aiOutputText TO aiRawOutput")
        db.execSQL("ALTER TABLE upi_transactions RENAME COLUMN aiStatus TO categorizationStatus")

        // Map the old two-state status onto the new pipeline states.
        db.execSQL(
            """
            UPDATE upi_transactions SET categorizationStatus = CASE categorizationStatus
                WHEN 'PENDING' THEN 'PENDING_AI'
                WHEN 'FAILED' THEN 'AI_FAILED'
                ELSE 'AI_DONE'
            END
            """.trimIndent()
        )

        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN aiError TEXT")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN sourceApp TEXT")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS merchant_rules (
                normalizedKey TEXT NOT NULL,
                displayName TEXT NOT NULL,
                category TEXT NOT NULL,
                sampleSnippet TEXT NOT NULL,
                updatedAt INTEGER NOT NULL,
                PRIMARY KEY(normalizedKey)
            )
            """.trimIndent()
        )
    }
}

/**
 * v5 -> v6: turns one-row-per-spelling rules into merchant graph nodes.
 *
 * The table is rebuilt rather than altered column by column so the upgraded schema is
 * byte-for-byte what a fresh install creates (no default-value drift between the two
 * paths). Existing user rules are preserved and seeded as `USER` source with `ANY`
 * direction, since the old table never recorded one.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS merchant_rules_new (
                normalizedKey TEXT NOT NULL,
                displayName TEXT NOT NULL,
                category TEXT NOT NULL,
                sampleSnippet TEXT NOT NULL,
                updatedAt INTEGER NOT NULL,
                aliases TEXT NOT NULL,
                direction TEXT NOT NULL,
                hits INTEGER NOT NULL,
                confidence REAL NOT NULL,
                source TEXT NOT NULL,
                lastUsedAt INTEGER NOT NULL,
                PRIMARY KEY(normalizedKey)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR REPLACE INTO merchant_rules_new (
                normalizedKey, displayName, category, sampleSnippet, updatedAt,
                aliases, direction, hits, confidence, source, lastUsedAt
            )
            SELECT normalizedKey, displayName, category, sampleSnippet, updatedAt,
                   '', 'ANY', 1, 1.0, 'USER', updatedAt
            FROM merchant_rules
            """.trimIndent()
        )
        db.execSQL("DROP TABLE merchant_rules")
        db.execSQL("ALTER TABLE merchant_rules_new RENAME TO merchant_rules")
    }
}

/**
 * v6 -> v7: merchant rules moved to their own database owned by `:core:ai-categorizer`.
 *
 * The old table is intentionally left in place: dropping it would destroy learned
 * merchant knowledge on upgrade. Nothing in this database reads it anymore.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // upi_transactions is unchanged; the merchant_rules table simply stops being mapped.
    }
}

/**
 * v7 -> v8: custom categories get their own table, and a payment can point at one.
 *
 * The fixed [TransactionCategory] enum is untouched: a custom-category row keeps a valid
 * fixed value in `category` (MISCELLANEOUS) and carries the user's name separately, so the
 * SMS parser, AI prompt and month grouping never see an unknown category.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE upi_transactions ADD COLUMN categorySource TEXT NOT NULL DEFAULT 'FIXED'"
        )
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN customCategoryName TEXT")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_categories (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                iconKey TEXT NOT NULL,
                isExpense INTEGER NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_custom_categories_name " +
                "ON custom_categories (name)"
        )
    }
}

/**
 * v8 -> v9: source-aware mutability and cross-source deduplication.
 *
 * Existing rows are preserved. The original intercepted text is backfilled into
 * `rawText`, and the source is inferred from what the old schema could express:
 * manual rows stay manual, credits came from UPI app notifications, debits from bank SMS.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE upi_transactions ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL_ENTRY'"
        )
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN rawText TEXT")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN secondaryRawText TEXT")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN utrRef TEXT")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN isMerged INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE upi_transactions ADD COLUMN deletedAt INTEGER")

        db.execSQL("UPDATE upi_transactions SET rawText = rawInterceptedText WHERE isManual = 0")
        db.execSQL(
            """
            UPDATE upi_transactions SET source = CASE
                WHEN isManual = 1 THEN 'MANUAL_ENTRY'
                WHEN direction = 'CREDIT' THEN 'UPI_NOTIFICATION'
                ELSE 'SMS_IMPORT'
            END
            """.trimIndent()
        )
    }
}

/**
 * v9 -> v10: the SMS review queue and the sender-specific learned formats.
 *
 * The review table deliberately has no raw-body column: only a masked message is kept,
 * and rows are deleted when resolved, dismissed or after 180 days.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sms_review_queue (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                sender TEXT NOT NULL,
                maskedBody TEXT NOT NULL,
                suggestedAmount TEXT,
                suggestedDirection TEXT,
                reason TEXT NOT NULL,
                upiRefId TEXT,
                vpa TEXT,
                merchantOrVpa TEXT,
                capturedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_sms_review_queue_capturedAt " +
                "ON sms_review_queue (capturedAt)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sms_sender_rules (
                sender TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                PRIMARY KEY(sender)
            )
            """.trimIndent()
        )
    }
}

/**
 * v10 -> v11: adds the unique (sender, maskedBody) review index.
 *
 * A v10 database was already shipped to test devices before this index existed, so the
 * schema version must move forward instead of changing v10 in place (Room verifies the
 * identity hash and otherwise refuses to open with "changed schema but forgot to update
 * the version number"). Existing duplicates are collapsed first, otherwise creating the
 * unique index would fail.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            DELETE FROM sms_review_queue
            WHERE id NOT IN (
                SELECT MIN(id) FROM sms_review_queue GROUP BY sender, maskedBody
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_sms_review_queue_sender_maskedBody " +
                "ON sms_review_queue (sender, maskedBody)"
        )
    }
}
