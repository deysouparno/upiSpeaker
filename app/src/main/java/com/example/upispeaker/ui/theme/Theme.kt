package com.example.upispeaker.ui.theme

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
        aiAccent = LightAiAccent,
        listeningDot = LightListeningDot,
        textMuted = LightTextMuted,
        cardBorder = LightCardBorder,
        cardBorderStrong = LightCardBorderStrong
    )
}

private val LightColorScheme = lightColorScheme(
    background = LightBackground,
    surface = LightSurface,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    primary = LightPrimary,
    secondary = LightSecondary,
    onBackground = LightOnBackground,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightOnSurfaceVariant,
    outlineVariant = LightOutlineVariant
)

private val DarkColorScheme = darkColorScheme(
    background = DarkBackground,
    surface = DarkSurface,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    primary = DarkPrimary,
    secondary = DarkSecondary,
    onBackground = DarkOnBackground,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outlineVariant = DarkOutlineVariant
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
            aiAccent = DarkAiAccent,
            listeningDot = DarkListeningDot,
            textMuted = DarkTextMuted,
            cardBorder = DarkCardBorder,
            cardBorderStrong = DarkCardBorderStrong
        )
    } else {
        ExtendedColors(
            creditText = LightCreditText,
            creditContainer = LightCreditContainer,
            debitText = LightDebitText,
            debitContainer = LightDebitContainer,
            aiAccent = LightAiAccent,
            listeningDot = LightListeningDot,
            textMuted = LightTextMuted,
            cardBorder = LightCardBorder,
            cardBorderStrong = LightCardBorderStrong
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
