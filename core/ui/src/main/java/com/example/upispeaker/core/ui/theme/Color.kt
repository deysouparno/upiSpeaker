package com.example.upispeaker.core.ui.theme

import androidx.compose.ui.graphics.Color

// Light — "Deep Pine Emerald & Charcoal" (paper)
val LightBackground = Color(0xFFF4F3EF)
val LightSurfaceCard = Color(0xFFFFFFFF)
val LightSurfaceSubtle = Color(0xFFEAE8E1)
val LightDividerHairline = Color(0xFFE6E4DE)
val LightCardBorder = Color(0xFFE4E2DC)
val LightTextPrimary = Color(0xFF111312)
val LightTextSecondary = Color(0xFF575B58)
val LightTextMuted = Color(0xFF8C908D)
val LightBrandPrimary = Color(0xFF0B5D3B)
val LightOnBrandPrimary = Color(0xFFFFFFFF)
val LightBrandContainer = Color(0xFFE2F1EA)
val LightOnBrandContainer = Color(0xFF08472D)
val LightCreditText = Color(0xFF0B6E43)
val LightCreditContainer = Color(0xFFE3F5EC)
val LightDebitText = Color(0xFFC42B23)
val LightDebitContainer = Color(0xFFFCE9E8)
val LightAiInsightAccent = Color(0xFF9A5B00)
val LightAiInsightContainer = Color(0xFFFEF4E4)

// Dark — "Deep Pine Emerald & Charcoal" (night)
val DarkBackground = Color(0xFF0E100F)
val DarkSurfaceCard = Color(0xFF171A18)
val DarkSurfaceSubtle = Color(0xFF212523)
val DarkDividerHairline = Color(0xFF262A28)
val DarkCardBorder = Color(0xFF252927)
val DarkTextPrimary = Color(0xFFF3F4F2)
val DarkTextSecondary = Color(0xFF9CA19E)
val DarkTextMuted = Color(0xFF686D6A)
val DarkBrandPrimary = Color(0xFF10B981)
val DarkOnBrandPrimary = Color(0xFF06281B)
val DarkBrandContainer = Color(0xFF122E23)
val DarkOnBrandContainer = Color(0xFF34D399)
val DarkCreditText = Color(0xFF2DD48F)
val DarkCreditContainer = Color(0xFF112B20)
val DarkDebitText = Color(0xFFF87166)
val DarkDebitContainer = Color(0xFF2E1615)
val DarkAiInsightAccent = Color(0xFFFBBF24)
val DarkAiInsightContainer = Color(0xFF292112)

data class ExtendedColors(
    val creditText: Color,
    val creditContainer: Color,
    val debitText: Color,
    val debitContainer: Color,
    val aiInsightAccent: Color,
    val aiInsightContainer: Color,
    val cardBorder: Color,
    val textMuted: Color
)
