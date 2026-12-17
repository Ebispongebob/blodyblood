package com.blodyblood.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Design tokens v2.0 — Lavender Light & Obsidian Dark with Electric Indigo & Warm Coral

internal val LightKeypadContainer = Color(0xFFECEEF5)
internal val DarkKeypadContainer = Color(0xFF13161F)

internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFF5B52F0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFECEBFF),
    onPrimaryContainer = Color(0xFF28208C),
    secondary = Color(0xFFFF7052),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFF1ED),
    onSecondaryContainer = Color(0xFF8C2A14),
    tertiary = Color(0xFF059669),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFECFDF5),
    onTertiaryContainer = Color(0xFF064E3B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = Color(0xFFF4F5FA),
    onBackground = Color(0xFF161925),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161925),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F7FC),
    surfaceContainer = Color(0xFFECEEF5),
    surfaceContainerHigh = Color(0xFFE5E7F0),
    surfaceContainerHighest = Color(0xFFDDE0EC),
    surfaceVariant = Color(0xFFF6F7FC),
    onSurfaceVariant = Color(0xFF646B82),
    outline = Color(0xFF949BB0),
    outlineVariant = Color(0xFFE5E7F0),
    inverseSurface = Color(0xFF181C26),
    inverseOnSurface = Color(0xFFF8FAFC),
    inversePrimary = Color(0xFF6C63FF),
)

internal val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF6C63FF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF23204A),
    onPrimaryContainer = Color(0xFFD8D5FF),
    secondary = Color(0xFFFF7E5F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF38211E),
    onSecondaryContainer = Color(0xFFFFCFC2),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF042F22),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFA7F3D0),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
    background = Color(0xFF0E1016),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF181C26),
    onSurface = Color(0xFFF8FAFC),
    surfaceContainerLowest = Color(0xFF13161F),
    surfaceContainerLow = Color(0xFF181C26),
    surfaceContainer = Color(0xFF202534),
    surfaceContainerHigh = Color(0xFF262C3D),
    surfaceContainerHighest = Color(0xFF2E354A),
    surfaceVariant = Color(0xFF202534),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF262C3D),
    inverseSurface = Color(0xFFF4F5FA),
    inverseOnSurface = Color(0xFF161925),
    inversePrimary = Color(0xFF5B52F0),
)

data class StatusColors(
    val text: Color,
    val dot: Color,
    val container: Color,
)

enum class StatusKind(val label: String) {
    NORMAL("正常"),
    HIGH("偏高"),
    CRITICAL("极高"),
    LOW("偏低"),
}

data class StatusPalette(
    val normal: StatusColors,
    val high: StatusColors,
    val critical: StatusColors,
    val low: StatusColors,
) {
    fun colorsFor(kind: StatusKind): StatusColors = when (kind) {
        StatusKind.NORMAL -> normal
        StatusKind.HIGH -> high
        StatusKind.CRITICAL -> critical
        StatusKind.LOW -> low
    }
}

internal val LightStatusPalette = StatusPalette(
    normal = StatusColors(text = Color(0xFF059669), dot = Color(0xFF059669), container = Color(0xFFECFDF5)),
    high = StatusColors(text = Color(0xFFD97706), dot = Color(0xFFD97706), container = Color(0xFFFEF3C7)),
    critical = StatusColors(text = Color(0xFFDC2626), dot = Color(0xFFDC2626), container = Color(0xFFFEE2E2)),
    low = StatusColors(text = Color(0xFF0284C7), dot = Color(0xFF0284C7), container = Color(0xFFE0F2FE)),
)

internal val DarkStatusPalette = StatusPalette(
    normal = StatusColors(text = Color(0xFF34D399), dot = Color(0xFF34D399), container = Color(0xFF064E3B)),
    high = StatusColors(text = Color(0xFFFBBF24), dot = Color(0xFFFBBF24), container = Color(0xFF451A03)),
    critical = StatusColors(text = Color(0xFFF87171), dot = Color(0xFFF87171), container = Color(0xFF450A0A)),
    low = StatusColors(text = Color(0xFF38BDF8), dot = Color(0xFF38BDF8), container = Color(0xFF0C4A6E)),
)
