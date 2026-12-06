package com.example.upispeaker.ui.theme

import androidx.compose.ui.graphics.Color

// Light
val LightBackground = Color(0xFFF8FAFC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFFFFFFF)
val LightSurfaceContainerHigh = Color(0xFFF1F5F9)
val LightPrimary = Color(0xFF0284C7)
val LightSecondary = Color(0xFF0EA5E9)
val LightOnBackground = Color(0xFF0F172A)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF64748B)
val LightOutlineVariant = Color(0xFFE2E8F0)

val LightCreditText = Color(0xFF15803D)
val LightCreditContainer = Color(0xFFECFDF5)
val LightDebitText = Color(0xFFDC2626)
val LightDebitContainer = Color(0xFFFEF2F2)
val LightAiAccent = Color(0xFF7C3AED)
val LightListeningDot = Color(0xFF16A34A)
val LightTextMuted = Color(0xFF94A3B8)
val LightCardBorder = Color(0xFFE2E8F0)
val LightCardBorderStrong = Color(0xFFCBD5E1)

// Dark
val DarkBackground = Color(0xFF070B14)
val DarkSurface = Color(0xFF0F172A)
val DarkSurfaceContainerLow = Color(0xFF0F172A)
val DarkSurfaceContainerHigh = Color(0xFF131E33)
val DarkPrimary = Color(0xFF38BDF8)
val DarkSecondary = Color(0xFF60A5FA)
val DarkOnBackground = Color(0xFFF8FAFC)
val DarkOnSurface = Color(0xFFF8FAFC)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutlineVariant = Color(0xFF1E293B)

val DarkCreditText = Color(0xFF22C55E)
val DarkCreditContainer = Color(0xFF122B24)
val DarkDebitText = Color(0xFFF87171)
val DarkDebitContainer = Color(0xFF2C151D)
val DarkAiAccent = Color(0xFFA78BFA)
val DarkListeningDot = Color(0xFF22C55E)
val DarkTextMuted = Color(0xFF64748B)
val DarkCardBorder = Color(0xFF1E293B)
val DarkCardBorderStrong = Color(0xFF26354F)

data class ExtendedColors(
    val creditText: Color,
    val creditContainer: Color,
    val debitText: Color,
    val debitContainer: Color,
    val aiAccent: Color,
    val listeningDot: Color,
    val textMuted: Color,
    val cardBorder: Color,
    val cardBorderStrong: Color
)
