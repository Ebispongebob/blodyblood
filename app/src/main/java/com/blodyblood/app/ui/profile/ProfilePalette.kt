package com.blodyblood.app.ui.profile

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.blodyblood.app.ui.theme.LocalBlodyColors

@Immutable
data class ProfilePalette(
    val pageBackground: Color,
    val skyTop: Color,
    val card: Color,
    val cardBorder: Color,
    val pale: Color,
    val active: Color,
    val line: Color,
    val ink: Color,
    val secondary: Color,
    val teal: Color,
    val onTeal: Color,
    val coral: Color,
    val coralBg: Color,
    val red: Color,
    val redBg: Color,
    val warn: Color,
    val warnBg: Color,
    val disabledTrack: Color,
    val disabledThumb: Color,
)

@Composable
fun rememberProfilePalette(): ProfilePalette {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val blody = LocalBlodyColors.current
    return ProfilePalette(
        pageBackground = scheme.background,
        skyTop = scheme.background,
        card = blody.card,
        cardBorder = blody.cardBorder,
        pale = blody.surfaceVariant,
        active = scheme.primaryContainer,
        line = scheme.outlineVariant,
        ink = scheme.onSurface,
        secondary = scheme.onSurfaceVariant,
        teal = scheme.primary,
        onTeal = scheme.onPrimary,
        coral = scheme.secondary,
        coralBg = scheme.secondaryContainer,
        red = blody.statusPalette.critical.text,
        redBg = blody.statusPalette.critical.container,
        warn = blody.statusPalette.high.text,
        warnBg = blody.statusPalette.high.container,
        disabledTrack = if (dark) Color(0xFF262C3D) else Color(0xFFE5E7F0),
        disabledThumb = if (dark) Color(0xFF94A3B8) else Color(0xFFFFFFFF),
    )
}
