package com.blodyblood.app.ui.profile

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

@Immutable
data class ProfilePalette(
    val pageBackground: Color,
    val skyTop: Color,
    val card: Color,
    val pale: Color,
    val active: Color,
    val line: Color,
    val ink: Color,
    val secondary: Color,
    val teal: Color,
    val onTeal: Color,
    val red: Color,
    val redBg: Color,
    val warn: Color,
    val warnBg: Color,
    val disabledTrack: Color,
    val disabledThumb: Color,
)

private val LightProfilePalette = ProfilePalette(
    pageBackground = Color(0xFFF2F7F6),
    skyTop = Color(0xFFE1F3F0),
    card = Color(0xFFFFFFFF),
    pale = Color(0xFFF1F6F5),
    active = Color(0xFFD5F1E9),
    line = Color(0xFFE5ECEA),
    ink = Color(0xFF173733),
    secondary = Color(0xFF526E6A),
    teal = Color(0xFF006D61),
    onTeal = Color(0xFFFFFFFF),
    red = Color(0xFFB23137),
    redBg = Color(0xFFFFE9E9),
    warn = Color(0xFFA14C08),
    warnBg = Color(0xFFFFF0DC),
    disabledTrack = Color(0xFFCCDCD8),
    disabledThumb = Color(0xFFFFFFFF),
)

private val DarkProfilePalette = ProfilePalette(
    pageBackground = Color(0xFF0E1B19),
    skyTop = Color(0xFF1B3E3B),
    card = Color(0xFF142421),
    pale = Color(0xFF213532),
    active = Color(0xFF204B43),
    line = Color(0xFF2E4440),
    ink = Color(0xFFE4F3EF),
    secondary = Color(0xFFACC4BF),
    teal = Color(0xFF81DFCA),
    onTeal = Color(0xFF07382F),
    red = Color(0xFFFFABA9),
    redBg = Color(0xFF552B2C),
    warn = Color(0xFFFFD69E),
    warnBg = Color(0xFF583914),
    disabledTrack = Color(0xFF2C4540),
    disabledThumb = Color(0xFFACC4BF),
)

@Composable
fun rememberProfilePalette(): ProfilePalette {
    val dark = isSystemInDarkTheme()
    return remember(dark) { if (dark) DarkProfilePalette else LightProfilePalette }
}
