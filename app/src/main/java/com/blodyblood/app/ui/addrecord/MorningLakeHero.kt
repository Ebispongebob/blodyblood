package com.blodyblood.app.ui.addrecord

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.domain.GlucoseStatus
import com.blodyblood.app.ui.components.MorningLakeSceneryColors
import com.blodyblood.app.ui.components.StatusChip
import com.blodyblood.app.ui.components.drawMorningLakeScenery
import com.blodyblood.app.ui.theme.KeyReadingTextStyle
import com.blodyblood.app.ui.theme.LocalBlodyColors
import com.blodyblood.app.ui.theme.StatusKind

internal data class MorningLakePalette(
    val skyTop: Color,
    val skyBottom: Color,
    val pageBackground: Color,
    val sun: Color,
    val sunGlow: Color,
    val farHill: Color,
    val midHill: Color,
    val nearShore: Color,
    val pine: Color,
    val bird: Color,
    val waterLine: Color,
    val heroText: Color,
    val heroSubText: Color,
    val emptyPillBg: Color,
    val emptyPillText: Color,
    val errorPillBg: Color,
    val errorPillText: Color,
    val unselectedPillBg: Color,
    val unselectedPillText: Color,
    val selectedPeriodBg: Color,
    val selectedPeriodText: Color,
    val selectedTagBg: Color,
    val selectedTagBorder: Color,
    val selectedTagText: Color,
    val accentIcon: Color,
    val divider: Color,
    val dockBg: Color,
    val keyBg: Color,
    val keyBorder: Color,
    val keyText: Color,
    val saveEnabledBg: Color,
    val saveEnabledText: Color,
    val saveDisabledBg: Color,
    val saveDisabledText: Color,
)

@Composable
internal fun rememberMorningLakePalette(
    darkTheme: Boolean = isSystemInDarkTheme(),
): MorningLakePalette = if (darkTheme) {
    MorningLakePalette(
        skyTop = Color(0xFF132A27),
        skyBottom = Color(0xFF193531),
        pageBackground = Color(0xFF111A19),
        sun = Color(0xFFF6D49A),
        sunGlow = Color(0x33F6D49A),
        farHill = Color(0xFF1C3B36),
        midHill = Color(0xFF234943),
        nearShore = Color(0xFF2D5D55),
        pine = Color(0xFF3A736A),
        bird = Color(0xFF5A9A8F),
        waterLine = Color(0xFF336159),
        heroText = Color(0xFFEAF2F0),
        heroSubText = Color(0xFFA8BEBA),
        emptyPillBg = Color(0xCC162624),
        emptyPillText = Color(0xFFC2D4D1),
        errorPillBg = Color(0xFFF7DFDC),
        errorPillText = Color(0xFFA6261E),
        unselectedPillBg = Color(0xFF1C2A28),
        unselectedPillText = Color(0xFFD5E3E0),
        selectedPeriodBg = Color(0xFF79DFCA),
        selectedPeriodText = Color(0xFF062A26),
        selectedTagBg = Color(0xFF153A35),
        selectedTagBorder = Color(0xFF79DFCA),
        selectedTagText = Color(0xFF9CECE0),
        accentIcon = Color(0xFF79DFCA),
        divider = Color(0xFF223330),
        dockBg = Color(0xFF14211F),
        keyBg = Color(0xFF1F302D),
        keyBorder = Color(0xFF2A3E3A),
        keyText = Color(0xFFEAF2F0),
        saveEnabledBg = Color(0xFF79DFCA),
        saveEnabledText = Color(0xFF062A26),
        saveDisabledBg = Color(0xFF233633),
        saveDisabledText = Color(0xFF839C97),
    )
} else {
    MorningLakePalette(
        skyTop = Color(0xFFE8F4F2),
        skyBottom = Color(0xFFF2F9F8),
        pageBackground = Color(0xFFFFFFFF),
        sun = Color(0xFFF7C780),
        sunGlow = Color(0x40F7C780),
        farHill = Color(0xFFC8E4DE),
        midHill = Color(0xFFA6D2CA),
        nearShore = Color(0xFF79B7AE),
        pine = Color(0xFF5D9E95),
        bird = Color(0xFF5C9C93),
        waterLine = Color(0xFFB3D8D1),
        heroText = Color(0xFF122B28),
        heroSubText = Color(0xFF556E6B),
        emptyPillBg = Color(0xDDE4F0EE),
        emptyPillText = Color(0xFF47625F),
        errorPillBg = Color(0xFFFCE9E7),
        errorPillText = Color(0xFFB3261E),
        unselectedPillBg = Color(0xFFF2F6F5),
        unselectedPillText = Color(0xFF243937),
        selectedPeriodBg = Color(0xFF00736D),
        selectedPeriodText = Color(0xFFFFFFFF),
        selectedTagBg = Color(0xFFE0F3EF),
        selectedTagBorder = Color(0xFF00736D),
        selectedTagText = Color(0xFF005C57),
        accentIcon = Color(0xFF00736D),
        divider = Color(0xFFE6EEEC),
        dockBg = Color(0xFFEBF2F1),
        keyBg = Color(0xFFFFFFFF),
        keyBorder = Color(0xFFDCE7E5),
        keyText = Color(0xFF122B28),
        saveEnabledBg = Color(0xFF00736D),
        saveEnabledText = Color(0xFFFFFFFF),
        saveDisabledBg = Color(0xFFD1DFDD),
        saveDisabledText = Color(0xFF778F8C),
    )
}

@Composable
internal fun MorningLakeTopBar(
    title: String = "记录血糖",
    canSave: Boolean,
    palette: MorningLakePalette,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.skyTop)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(56.dp)
            .padding(horizontal = 4.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = palette.heroText,
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = palette.heroText,
            modifier = Modifier.align(Alignment.Center),
        )

        TextButton(
            onClick = onSave,
            enabled = canSave,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(48.dp),
        ) {
            Text(
                text = "保存",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (canSave) {
                    palette.accentIcon
                } else {
                    palette.heroSubText.copy(alpha = 0.55f)
                },
            )
        }
    }
}

@Composable
internal fun MorningLakeReadingHero(
    state: AddRecordUiState,
    palette: MorningLakePalette,
) {
    val statusPalette = LocalBlodyColors.current.statusPalette
    val status = state.status
    val kind = status?.let { statusKind(it) }
    val displayValue = if (state.isEmpty) "—" else state.input
    val displayColor = when (status) {
        GlucoseStatus.LOW -> statusPalette.low.text
        GlucoseStatus.HIGH -> statusPalette.high.text
        GlucoseStatus.CRITICAL -> statusPalette.critical.text
        else -> palette.heroText
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.skyTop, palette.skyBottom, palette.pageBackground),
                ),
            ),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .matchParentSize(),
        ) {
            drawMorningLakeScene(palette)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 28.dp, start = 20.dp, end = 20.dp)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = displayValue,
                    style = KeyReadingTextStyle.copy(
                        fontSize = 46.sp,
                        lineHeight = 52.sp,
                    ),
                    color = displayColor,
                    modifier = Modifier.semantics {
                        contentDescription = if (state.isEmpty) {
                            "当前血糖 未输入 ${state.unit.symbol}"
                        } else {
                            "当前血糖 $displayValue ${state.unit.symbol}"
                        }
                    },
                )
                Text(
                    text = state.unit.symbol,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.heroSubText,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            when {
                kind != null -> {
                    StatusChip(
                        kind = kind,
                        text = kind.label,
                        showDot = true,
                    )
                }
                state.isEmpty -> {
                    Text(
                        text = "请输入血糖值",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = palette.emptyPillText,
                        modifier = Modifier
                            .background(palette.emptyPillBg, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
                else -> {
                    val message = state.validationMessage.orEmpty()
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = palette.errorPillText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(palette.errorPillBg, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                            .semantics { contentDescription = "输入校验：$message" },
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawMorningLakeScene(palette: MorningLakePalette) {
    drawMorningLakeScenery(
        MorningLakeSceneryColors(
            fadeTarget = palette.pageBackground,
            sun = palette.sun,
            sunGlow = palette.sunGlow,
            farHill = palette.farHill,
            midHill = palette.midHill,
            nearShore = palette.nearShore,
            pine = palette.pine,
            bird = palette.bird,
            waterLine = palette.waterLine,
        ),
    )
}

private fun statusKind(status: GlucoseStatus): StatusKind = when (status) {
    GlucoseStatus.LOW -> StatusKind.LOW
    GlucoseStatus.NORMAL -> StatusKind.NORMAL
    GlucoseStatus.HIGH -> StatusKind.HIGH
    GlucoseStatus.CRITICAL -> StatusKind.CRITICAL
}
