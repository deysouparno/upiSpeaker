package com.example.upispeaker.ui.theme

import androidx.compose.ui.graphics.Color

// Light
val LightBackground = Color(0xFFF6F8FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainerHigh = Color(0xFFEDF2F7)
val LightPrimary = Color(0xFF1649D8)
val LightSecondary = Color(0xFF0284C7)
val LightOnBackground = Color(0xFF0F172A)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutlineVariant = Color(0xFFE2E8F0)

val LightCreditText = Color(0xFF059669)
val LightCreditContainer = Color(0xFFECFDF5)
val LightStatusActive = Color(0xFF16A34A)
val LightStatusWarning = Color(0xFFDC2626)

// Dark
val DarkBackground = Color(0xFF070D19)
val DarkSurface = Color(0xFF0F192E)
val DarkSurfaceContainerHigh = Color(0xFF172542)
val DarkPrimary = Color(0xFF3B76FF)
val DarkSecondary = Color(0xFF00D4FF)
val DarkOnBackground = Color(0xFFF4F7FC)
val DarkOnSurface = Color(0xFFF4F7FC)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutlineVariant = Color(0xFF1E2E4D)

val DarkCreditText = Color(0xFF10B981)
val DarkCreditContainer = Color(0xFF062B20)
val DarkStatusActive = Color(0xFF22C55E)
val DarkStatusWarning = Color(0xFFF43F5E)

data class ExtendedColors(
    val creditText: Color,
    val creditContainer: Color,
    val statusActive: Color,
    val statusWarning: Color
)