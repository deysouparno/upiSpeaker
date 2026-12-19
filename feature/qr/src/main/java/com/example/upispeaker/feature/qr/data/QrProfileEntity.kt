package com.example.upispeaker.feature.qr.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved UPI standee: who is being paid and at which UPI ID.
 *
 * [isPrimary] decides which QR the carousel opens on; [sortOrder] keeps the rest in the
 * order the user arranged them in.
 */
@Entity(tableName = "qr_profiles")
data class QrProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val upiId: String,
    val payeeName: String,
    val isPrimary: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /** One of [com.example.upispeaker.feature.qr.QrCardTheme.key]. */
    val themeKey: String = "INK",
    /** Keep the QR matrix classic dark ink even when the header is colored. */
    @ColumnInfo(defaultValue = "1") val useBlackQrMatrix: Boolean = true
)
