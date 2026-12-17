package com.blodyblood.app.ui.history

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.blodyblood.app.ui.theme.LocalBlodyColors

data class HistoryPalette(
    val skyTop: Color,
    val pageBackground: Color,
    val card: Color,
    val cardBorder: Color,
    val ink: Color,
    val secondary: Color,
    val teal: Color,
    val onTeal: Color,
    val active: Color,
    val pale: Color,
    val line: Color,
    val red: Color,
    val redBg: Color,
)

@Composable
fun rememberHistoryPalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): HistoryPalette {
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    return HistoryPalette(
        skyTop = scheme.background,
        pageBackground = scheme.background,
        card = blody.card,
        cardBorder = blody.cardBorder,
        ink = scheme.onSurface,
        secondary = scheme.onSurfaceVariant,
        teal = scheme.primary,
        onTeal = scheme.onPrimary,
        active = scheme.primaryContainer,
        pale = blody.surfaceVariant,
        line = scheme.outlineVariant,
        red = blody.statusPalette.critical.text,
        redBg = blody.statusPalette.critical.container,
    )
}
