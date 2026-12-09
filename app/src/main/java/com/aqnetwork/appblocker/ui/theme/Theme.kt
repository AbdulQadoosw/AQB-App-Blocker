package com.aqnetwork.appblocker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryEmerald,
    secondary = IndigoFocus,
    background = BgMain,
    surface = BgCard,
    onPrimary = FgText,
    onSecondary = FgText,
    onBackground = FgText,
    onSurface = FgText
)

@Composable
fun AqnAppBlockerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
