package com.example.upispeaker.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.example.upispeaker.core.ui.theme.HeroCurrencyStyle
import com.example.upispeaker.core.ui.theme.HeroDecimalStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors

/**
 * The large "Today's Collection" figure: integer rupees use the ink colour while the
 * decimal suffix drops to a smaller, muted style. Both stay tabular so updates do not
 * shift the surrounding layout.
 */
@Composable
fun HeroCurrencyAmount(amount: Double, modifier: Modifier = Modifier) {
    val formatted = formatCurrency(amount)
    val decimalIndex = formatted.lastIndexOf('.')
    val whole = if (decimalIndex >= 0) formatted.substring(0, decimalIndex) else formatted
    val fraction = if (decimalIndex >= 0) formatted.substring(decimalIndex) else ""
    val muted = LocalExtendedColors.current.textMuted

    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) {
                append(whole)
            }
            if (fraction.isNotEmpty()) {
                withStyle(
                    SpanStyle(
                        color = muted,
                        fontSize = HeroDecimalStyle.fontSize,
                        fontWeight = HeroDecimalStyle.fontWeight,
                        letterSpacing = HeroDecimalStyle.letterSpacing
                    )
                ) {
                    append(fraction)
                }
            }
        },
        style = HeroCurrencyStyle,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}
