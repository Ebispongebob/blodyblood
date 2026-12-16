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
    val pad: Color,
    val ink: Color,
    val secondary: Color,
    val teal: Color,
    val onTeal: Color,
    val active: Color,
    val line: Color,
    val band: Color,
    val ok: Color,
)

@Composable
fun rememberTrendsPalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): TrendsPalette {
    val pageBg = MaterialTheme.colorScheme.background
    val cardBg = LocalBlodyColors.current.card
    return if (darkTheme) {
        TrendsPalette(
            skyTop = Color(0xFF1B3E3B),
            pageBackground = pageBg,
            card = cardBg,
            pad = Color(0xFF0E1C1A),
            ink = Color(0xFFE4F3EF),
            secondary = Color(0xFFACC4BF),
            teal = Color(0xFF81DFCA),
            onTeal = Color(0xFF07382F),
            active = Color(0xFF204B43),
            line = Color(0xFF2E4440),
            band = Color(0xFF235045),
            ok = Color(0xFF9BE4BC),
        )
    } else {
        TrendsPalette(
            skyTop = Color(0xFFE1F3F0),
            pageBackground = pageBg,
            card = cardBg,
            pad = Color(0xFFE7EFED),
            ink = Color(0xFF173733),
            secondary = Color(0xFF526E6A),
            teal = Color(0xFF006D61),
            onTeal = Color(0xFFFFFFFF),
            active = Color(0xFFD5F1E9),
            line = Color(0xFFE5ECEA),
            band = Color(0xFFD6F0E6),
            ok = Color(0xFF146744),
        )
    }
}
