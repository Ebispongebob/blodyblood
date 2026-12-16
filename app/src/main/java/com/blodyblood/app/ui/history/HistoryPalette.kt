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
    val pageBg = MaterialTheme.colorScheme.background
    val cardBg = LocalBlodyColors.current.card
    return if (darkTheme) {
        HistoryPalette(
            skyTop = Color(0xFF1B3E3B),
            pageBackground = pageBg,
            card = cardBg,
            ink = Color(0xFFE4F3EF),
            secondary = Color(0xFFACC4BF),
            teal = Color(0xFF81DFCA),
            onTeal = Color(0xFF07382F),
            active = Color(0xFF204B43),
            pale = Color(0xFF213532),
            line = Color(0xFF2E4440),
            red = Color(0xFFFFABA9),
            redBg = Color(0xFF552B2C),
        )
    } else {
        HistoryPalette(
            skyTop = Color(0xFFE1F3F0),
            pageBackground = pageBg,
            card = cardBg,
            ink = Color(0xFF173733),
            secondary = Color(0xFF526E6A),
            teal = Color(0xFF006D61),
            onTeal = Color(0xFFFFFFFF),
            active = Color(0xFFD5F1E9),
            pale = Color(0xFFF1F6F5),
            line = Color(0xFFE5ECEA),
            red = Color(0xFFB23137),
            redBg = Color(0xFFFFE9E9),
        )
    }
}
