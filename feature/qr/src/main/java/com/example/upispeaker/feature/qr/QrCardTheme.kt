package com.example.upispeaker.feature.qr

import androidx.compose.ui.graphics.Color

/**
 * Mature color themes for a QR standee card.
 *
 * [argb] is also used as the QR module ink. Every theme is dark enough on white
 * (contrast ratio >= 7:1) to stay reliably scannable with any UPI app camera.
 */
enum class QrCardTheme(val key: String, val displayName: String, val argb: Int) {
    /** Default: Deep Pine Emerald. */
    PINE("PINE", "Pine", 0xFF0B5D3B.toInt()),

    /** Obsidian Charcoal. */
    INK("INK", "Ink", 0xFF18181B.toInt()),

    /** Deep Slate Navy. */
    SLATE("SLATE", "Slate", 0xFF1E293B.toInt()),

    /** Warm Espresso / Bronze. */
    BRONZE("BRONZE", "Bronze", 0xFF3E2723.toInt());

    val color: Color get() = Color(argb)

    companion object {
        fun fromKey(key: String?): QrCardTheme = entries.firstOrNull { it.key == key } ?: PINE
    }
}
