package com.blodyblood.app.ui.trends

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.blodyblood.app.ui.theme.LocalBlodyColors

data class TrendsPalette(
    val skyTop: Color,
    val pageBackground: Color,
    val card: Color,
    val cardBorder: Color,
    val pad: Color,
    val ink: Color,
    val secondary: Color,
    val teal: Color,
    val onTeal: Color,
    val selection: Color,
    val coral: Color,
    val active: Color,
    val line: Color,
    val band: Color,
    val ok: Color,
)

@Composable
fun rememberTrendsPalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): TrendsPalette {
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    return TrendsPalette(
        skyTop = scheme.background,
        pageBackground = scheme.background,
        card = blody.card,
        cardBorder = blody.cardBorder,
        pad = blody.keypadContainer,
        ink = scheme.onSurface,
        secondary = scheme.onSurfaceVariant,
        teal = scheme.primary,
        onTeal = scheme.onPrimary,
        selection = if (darkTheme) scheme.onPrimaryContainer else scheme.primary,
        coral = scheme.secondary,
        active = scheme.primaryContainer,
        line = scheme.outlineVariant,
        band = if (darkTheme) Color(0x336C63FF) else Color(0x1F5B52F0),
        ok = blody.statusPalette.normal.text,
    )
}
