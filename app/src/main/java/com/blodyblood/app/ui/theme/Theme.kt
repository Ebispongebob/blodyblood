package com.blodyblood.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object BlodySpacing {
    val ScreenHorizontal: Dp = 16.dp
    val CardSpacing: Dp = 12.dp
    val CardPadding: Dp = 16.dp
    val ListItemSpacing: Dp = 8.dp
    val MinTouchTarget: Dp = 48.dp
    val FloatingDockCornerRadius: Dp = 32.dp
    val FloatingDockBottomClearance: Dp = 104.dp
}

@Immutable
data class BlodyExtendedColors(
    val statusPalette: StatusPalette,
    val card: Color,
    val cardBorder: Color,
    val bottomBar: Color,
    val keypadContainer: Color,
    val surfaceVariant: Color,
    val isDark: Boolean,
)

val LocalBlodyColors = staticCompositionLocalOf<BlodyExtendedColors> {
    error("BlodyTheme 未提供 LocalBlodyColors")
}

object BlodyTheme {
    val spacing: BlodySpacing = BlodySpacing
}

@Composable
fun BlodyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        BlodyExtendedColors(
            statusPalette = DarkStatusPalette,
            card = DarkColorScheme.surface,
            cardBorder = DarkColorScheme.outlineVariant,
            bottomBar = DarkColorScheme.surface,
            keypadContainer = DarkKeypadContainer,
            surfaceVariant = DarkColorScheme.surfaceVariant,
            isDark = true,
        )
    } else {
        BlodyExtendedColors(
            statusPalette = LightStatusPalette,
            card = LightColorScheme.surface,
            cardBorder = LightColorScheme.outlineVariant,
            bottomBar = LightColorScheme.surface,
            keypadContainer = LightKeypadContainer,
            surfaceVariant = LightColorScheme.surfaceVariant,
            isDark = false,
        )
    }

    CompositionLocalProvider(LocalBlodyColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BlodyTypography,
            shapes = BlodyShapes,
            content = content,
        )
    }
}
