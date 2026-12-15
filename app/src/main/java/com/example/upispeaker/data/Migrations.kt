package com.example.upispeaker.data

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
 * paths). Existing user rules are preserved and seeded as [MerchantRuleEntity.SOURCE_USER]
 * with `ANY` direction, since the old table never recorded one.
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
