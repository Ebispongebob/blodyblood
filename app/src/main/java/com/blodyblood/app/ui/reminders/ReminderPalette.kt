package com.blodyblood.app.ui.reminders

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.blodyblood.app.ui.theme.LocalBlodyColors

internal data class ReminderPalette(
    val skyTop: Color,
    val pageBackground: Color,
    val cardBg: Color,
    val timerCardStart: Color,
    val timerCardEnd: Color,
    val timerCardBorder: Color,
    val timerIconBg: Color,
    val softButtonBg: Color,
    val softButtonText: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val disabledTimeText: Color,
    val divider: Color,
    val fieldBg: Color,
    val fieldBorder: Color,
    val pillUnselectedBg: Color,
    val pillSelectedBg: Color,
    val pillSelectedBorder: Color,
    val pillSelectedText: Color,
    val glucoseBadgeBg: Color,
    val glucoseBadgeIcon: Color,
    val medicationBadgeBg: Color,
    val medicationBadgeIcon: Color,
    val insulinBadgeBg: Color,
    val insulinBadgeIcon: Color,
    val offBadgeBg: Color,
    val offBadgeIcon: Color,
    val warnBannerBg: Color,
    val warnBannerText: Color,
    val dangerText: Color,
    val timeCardBg: Color,
)

@Composable
internal fun rememberReminderPalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): ReminderPalette {
    val scheme = MaterialTheme.colorScheme
    val card = LocalBlodyColors.current.card
    return if (darkTheme) {
        ReminderPalette(
            skyTop = Color(0xFF132A27),
            pageBackground = scheme.background,
            cardBg = card,
            timerCardStart = Color(0xFF193C37),
            timerCardEnd = Color(0xFF14312D),
            timerCardBorder = Color(0xFF234D46),
            timerIconBg = Color(0xFF214A43),
            softButtonBg = Color(0xFF24433F),
            softButtonText = Color(0xFF82D5D1),
            primaryText = Color(0xFFEAF2F0),
            secondaryText = Color(0xFFA8BEBA),
            disabledTimeText = Color(0xFF8CA4A0),
            divider = Color(0xFF263835),
            fieldBg = Color(0xFF1D2928),
            fieldBorder = Color(0xFF334744),
            pillUnselectedBg = Color(0xFF1E2B2A),
            pillSelectedBg = Color(0xFF1E4944),
            pillSelectedBorder = Color(0xFF82D5D1),
            pillSelectedText = Color(0xFF82D5D1),
            glucoseBadgeBg = Color(0xFF1A3E39),
            glucoseBadgeIcon = Color(0xFF82D5D1),
            medicationBadgeBg = Color(0xFF1D334A),
            medicationBadgeIcon = Color(0xFF90CAF9),
            insulinBadgeBg = Color(0xFF33304A),
            insulinBadgeIcon = Color(0xFFC6BCFE),
            offBadgeBg = Color(0xFF212B2A),
            offBadgeIcon = Color(0xFF8CA4A0),
            warnBannerBg = Color(0xFF4A2E0B),
            warnBannerText = Color(0xFFFFCC80),
            dangerText = Color(0xFFFF8A80),
            timeCardBg = Color(0xFF16322E),
        )
    } else {
        ReminderPalette(
            skyTop = Color(0xFFE1F3F0),
            pageBackground = scheme.background,
            cardBg = card,
            timerCardStart = Color(0xFFDDF3EF),
            timerCardEnd = Color(0xFFEAF7F5),
            timerCardBorder = Color(0xFFC9EAE4),
            timerIconBg = Color(0xFFFFFFFF),
            softButtonBg = Color(0xFFFFFFFF),
            softButtonText = Color(0xFF006D65),
            primaryText = Color(0xFF173733),
            secondaryText = Color(0xFF526E6A),
            disabledTimeText = Color(0xFF5D7672),
            divider = Color(0xFFE5ECEA),
            fieldBg = Color(0xFFF2F6F5),
            fieldBorder = Color(0xFFD9E4E2),
            pillUnselectedBg = Color(0xFFF2F6F5),
            pillSelectedBg = Color(0xFFDDF3EF),
            pillSelectedBorder = Color(0xFF006D65),
            pillSelectedText = Color(0xFF006D65),
            glucoseBadgeBg = Color(0xFFDDF3EF),
            glucoseBadgeIcon = Color(0xFF006D65),
            medicationBadgeBg = Color(0xFFE6F0FC),
            medicationBadgeIcon = Color(0xFF1565C0),
            insulinBadgeBg = Color(0xFFF0EDFC),
            insulinBadgeIcon = Color(0xFF605590),
            offBadgeBg = Color(0xFFF0F4F3),
            offBadgeIcon = Color(0xFF6A807C),
            warnBannerBg = Color(0xFFFFF3E0),
            warnBannerText = Color(0xFF9A4D00),
            dangerText = Color(0xFFC62828),
            timeCardBg = Color(0xFFE4F4F1),
        )
    }
}
