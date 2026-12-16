package com.blodyblood.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFF00797B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA7F0EC),
    onPrimaryContainer = Color(0xFF00201F),
    secondary = Color(0xFF4A6363),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E6),
    onSecondaryContainer = Color(0xFF051F1F),
    tertiary = Color(0xFF4B607C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD3E4FF),
    onTertiaryContainer = Color(0xFF041C35),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5F8F8),
    onBackground = Color(0xFF171D1D),
    surface = Color(0xFFF5F8F8),
    onSurface = Color(0xFF171D1D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4F4),
    surfaceContainer = Color(0xFFEAEFEF),
    surfaceContainerHigh = Color(0xFFE4E9E9),
    surfaceContainerHighest = Color(0xFFDEE4E4),
    surfaceVariant = Color(0xFFDAE5E4),
    onSurfaceVariant = Color(0xFF3F4948),
    outline = Color(0xFF6F7979),
    outlineVariant = Color(0xFFBEC9C8),
    inverseSurface = Color(0xFF2B3231),
    inverseOnSurface = Color(0xFFECF2F1),
    inversePrimary = Color(0xFF82D5D1),
)

internal val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF82D5D1),
    onPrimary = Color(0xFF003735),
    primaryContainer = Color(0xFF00504F),
    onPrimaryContainer = Color(0xFFA7F0EC),
    secondary = Color(0xFFB0CCCA),
    onSecondary = Color(0xFF1B3534),
    secondaryContainer = Color(0xFF324B4A),
    onSecondaryContainer = Color(0xFFCCE8E6),
    tertiary = Color(0xFFB3C8E8),
    onTertiary = Color(0xFF1C314B),
    tertiaryContainer = Color(0xFF334863),
    onTertiaryContainer = Color(0xFFD3E4FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1514),
    onBackground = Color(0xFFDEE4E4),
    surface = Color(0xFF0E1514),
    onSurface = Color(0xFFDEE4E4),
    surfaceContainerLowest = Color(0xFF090F0F),
    surfaceContainerLow = Color(0xFF171D1D),
    surfaceContainer = Color(0xFF1B2121),
    surfaceContainerHigh = Color(0xFF252B2B),
    surfaceContainerHighest = Color(0xFF303636),
    surfaceVariant = Color(0xFF3F4948),
    onSurfaceVariant = Color(0xFFBEC9C8),
    outline = Color(0xFF889392),
    outlineVariant = Color(0xFF3F4948),
    inverseSurface = Color(0xFFDEE4E4),
    inverseOnSurface = Color(0xFF2B3231),
    inversePrimary = Color(0xFF00797B),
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

data class StatusPalette(val normal: StatusColors, val high: StatusColors, val critical: StatusColors, val low: StatusColors) {
    fun colorsFor(kind: StatusKind): StatusColors = when (kind) {
        StatusKind.NORMAL -> normal
        StatusKind.HIGH -> high
        StatusKind.CRITICAL -> critical
        StatusKind.LOW -> low
    }
}

internal val LightStatusPalette = StatusPalette(
    normal = StatusColors(text = Color(0xFF1B5E20), dot = Color(0xFF2E7D32), container = Color(0xFFE8F5E9)),
    high = StatusColors(text = Color(0xFFBF360C), dot = Color(0xFFE65100), container = Color(0xFFFFF3E0)),
    critical = StatusColors(text = Color(0xFFC62828), dot = Color(0xFFC62828), container = Color(0xFFFFEBEE)),
    low = StatusColors(text = Color(0xFF1565C0), dot = Color(0xFF1565C0), container = Color(0xFFE3F2FD)),
)

internal val DarkStatusPalette = StatusPalette(
    normal = StatusColors(text = Color(0xFFA5D6A7), dot = Color(0xFF66BB6A), container = Color(0xFF14351A)),
    high = StatusColors(text = Color(0xFFFFCC80), dot = Color(0xFFFF9800), container = Color(0xFF4A2508)),
    critical = StatusColors(text = Color(0xFFEF9A9A), dot = Color(0xFFEF5350), container = Color(0xFF4A1414)),
    low = StatusColors(text = Color(0xFF90CAF9), dot = Color(0xFF42A5F5), container = Color(0xFF0D2A4A)),
)
