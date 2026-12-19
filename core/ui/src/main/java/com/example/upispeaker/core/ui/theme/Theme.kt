package com.example.upispeaker.core.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        creditText = LightCreditText,
        creditContainer = LightCreditContainer,
        debitText = LightDebitText,
        debitContainer = LightDebitContainer,
        aiInsightAccent = LightAiInsightAccent,
        aiInsightContainer = LightAiInsightContainer,
        cardBorder = LightCardBorder,
        textMuted = LightTextMuted
    )
}

private val LightColorScheme = lightColorScheme(
    background = LightBackground,
    surface = LightSurfaceCard,
    surfaceContainerLowest = LightBackground,
    surfaceContainerLow = LightSurfaceCard,
    surfaceContainer = LightSurfaceCard,
    surfaceContainerHigh = LightSurfaceSubtle,
    surfaceContainerHighest = LightSurfaceSubtle,
    primary = LightBrandPrimary,
    onPrimary = LightOnBrandPrimary,
    primaryContainer = LightBrandContainer,
    onPrimaryContainer = LightOnBrandContainer,
    secondary = LightBrandPrimary,
    onSecondary = LightOnBrandPrimary,
    secondaryContainer = LightBrandContainer,
    onSecondaryContainer = LightOnBrandContainer,
    tertiary = LightAiInsightAccent,
    onTertiary = LightOnBrandPrimary,
    tertiaryContainer = LightAiInsightContainer,
    onTertiaryContainer = LightAiInsightAccent,
    onBackground = LightTextPrimary,
    onSurface = LightTextPrimary,
    onSurfaceVariant = LightTextSecondary,
    outline = LightCardBorder,
    outlineVariant = LightDividerHairline,
    error = LightDebitText,
    onError = LightOnBrandPrimary,
    errorContainer = LightDebitContainer,
    onErrorContainer = LightDebitText
)

private val DarkColorScheme = darkColorScheme(
    background = DarkBackground,
    surface = DarkSurfaceCard,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceCard,
    surfaceContainer = DarkSurfaceCard,
    surfaceContainerHigh = DarkSurfaceSubtle,
    surfaceContainerHighest = DarkSurfaceSubtle,
    primary = DarkBrandPrimary,
    onPrimary = DarkOnBrandPrimary,
    primaryContainer = DarkBrandContainer,
    onPrimaryContainer = DarkOnBrandContainer,
    secondary = DarkBrandPrimary,
    onSecondary = DarkOnBrandPrimary,
    secondaryContainer = DarkBrandContainer,
    onSecondaryContainer = DarkOnBrandContainer,
    tertiary = DarkAiInsightAccent,
    onTertiary = DarkBackground,
    tertiaryContainer = DarkAiInsightContainer,
    onTertiaryContainer = DarkAiInsightAccent,
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkCardBorder,
    outlineVariant = DarkDividerHairline,
    error = DarkDebitText,
    onError = DarkBackground,
    errorContainer = DarkDebitContainer,
    onErrorContainer = DarkDebitText
)

@Composable
fun UpiSpeakerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) {
        ExtendedColors(
            creditText = DarkCreditText,
            creditContainer = DarkCreditContainer,
            debitText = DarkDebitText,
            debitContainer = DarkDebitContainer,
            aiInsightAccent = DarkAiInsightAccent,
            aiInsightContainer = DarkAiInsightContainer,
            cardBorder = DarkCardBorder,
            textMuted = DarkTextMuted
        )
    } else {
        ExtendedColors(
            creditText = LightCreditText,
            creditContainer = LightCreditContainer,
            debitText = LightDebitText,
            debitContainer = LightDebitContainer,
            aiInsightAccent = LightAiInsightAccent,
            aiInsightContainer = LightAiInsightContainer,
            cardBorder = LightCardBorder,
            textMuted = LightTextMuted
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
    }
}
