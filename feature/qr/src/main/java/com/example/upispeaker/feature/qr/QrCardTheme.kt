package com.example.upispeaker.feature.qr

import androidx.compose.ui.graphics.Color

/**
 * Curated standee header themes: rich, low-saturation fintech colors instead of the old
 * bright emerald.
 *
 * Each theme carries three coordinated values:
 * - [headerArgb] paints the card header (and the amount accent),
 * - [qrInkArgb] is the optional tinted matrix ink (still near-black for scan safety),
 * - [accentArgb] is the subtle chip/pill tint on the white card body.
 *
 * The card body stays white or warm off-white in every theme.
 */
enum class QrCardTheme(
    val key: String,
    val displayName: String,
    val headerArgb: Int,
    val qrInkArgb: Int,
    val accentArgb: Int
) {
    INK("INK", "Obsidian", 0xFF18181B.toInt(), 0xFF111827.toInt(), 0xFFF4F4F5.toInt()),
    SLATE("SLATE", "Midnight Slate", 0xFF1E293B.toInt(), 0xFF0F172A.toInt(), 0xFFF1F5F9.toInt()),
    INDIGO("INDIGO", "Deep Indigo", 0xFF272A4E.toInt(), 0xFF1E2038.toInt(), 0xFFEEF2FF.toInt()),
    PINE("PINE", "Muted Pine", 0xFF1F3D36.toInt(), 0xFF142924.toInt(), 0xFFECF3F1.toInt()),
    PLUM("PLUM", "Dark Plum", 0xFF3B2336.toInt(), 0xFF261623.toInt(), 0xFFF5EFF3.toInt()),
    ESPRESSO("ESPRESSO", "Warm Espresso", 0xFF3E2C24.toInt(), 0xFF2A1D17.toInt(), 0xFFF5F1EE.toInt()),
    TEAL("TEAL", "Ocean Teal", 0xFF163B45.toInt(), 0xFF0F2A31.toInt(), 0xFFEDF4F6.toInt());

    val headerColor: Color get() = Color(headerArgb)
    val qrInkColor: Color get() = Color(qrInkArgb)
    val accentColor: Color get() = Color(accentArgb)

    companion object {
        val DEFAULT = INK

        /** Classic crisp dark ink for the QR matrix; contrasts ~18:1 on white. */
        val BlackQrInkArgb: Int = 0xFF111827.toInt()

        fun fromKey(key: String?): QrCardTheme = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * Matrix ink for a standee: classic dark ink by default (best for dim shop lighting), and
 * the theme's paired near-black only when the user explicitly turns that off.
 */
fun qrMatrixInkArgb(themeKey: String, useBlackQrMatrix: Boolean): Int =
    if (useBlackQrMatrix) QrCardTheme.BlackQrInkArgb else QrCardTheme.fromKey(themeKey).qrInkArgb
