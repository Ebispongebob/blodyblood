package com.blodyblood.app.ui.members

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.domain.memberAvatarInitial
import com.blodyblood.app.domain.normalizeAvatarColorIndex
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.LocalBlodyColors

data class MemberColorOption(
    val index: Int,
    val label: String,
    val lightBg: Color,
    val darkBg: Color,
) {
    fun bgColor(darkTheme: Boolean): Color = if (darkTheme) darkBg else lightBg
}

val MemberAvatarPalette: List<MemberColorOption> = listOf(
    MemberColorOption(0, "电光靛紫", Color(0xFF5B52F0), Color(0xFF6C63FF)),
    MemberColorOption(1, "暖珊瑚橙", Color(0xFFFF7052), Color(0xFFFF7E5F)),
    MemberColorOption(2, "翡翠青绿", Color(0xFF059669), Color(0xFF34D399)),
    MemberColorOption(3, "晴空天蓝", Color(0xFF0284C7), Color(0xFF38BDF8)),
    MemberColorOption(4, "琥珀暖金", Color(0xFFD97706), Color(0xFFFBBF24)),
    MemberColorOption(5, "暮梅绯粉", Color(0xFFC026D3), Color(0xFFE879F9)),
)

fun memberAvatarColor(index: Int, darkTheme: Boolean): Color =
    MemberAvatarPalette[normalizeAvatarColorIndex(index)].bgColor(darkTheme)

@Composable
fun MemberAvatarCircle(
    name: String,
    colorIndex: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    val bg = memberAvatarColor(colorIndex, darkTheme)
    val fontSizeSp = (size.value * 0.44f).coerceIn(11f, 24f).sp
    Box(
        modifier = modifier
            .requiredSize(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = memberAvatarInitial(name),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = fontSizeSp,
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
fun MemberSwitcherPill(
    member: FamilyMember,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val darkTheme = isSystemInDarkTheme()
    val cardBg = LocalBlodyColors.current.card.copy(alpha = if (darkTheme) 0.9f else 0.92f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val inkColor = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget)
            .clip(RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "当前成员 ${member.name}，点击切换成员" },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = 84.dp)
                .defaultMinSize(minHeight = 36.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(999.dp))
                .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MemberAvatarCircle(
                name = member.name,
                colorIndex = member.avatarColorIndex,
                size = 24.dp,
                darkTheme = darkTheme,
            )
            Text(
                text = member.name,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.requiredSize(18.dp),
            )
        }
    }
}

@Composable
fun AdaptiveMemberTopBar(
    member: FamilyMember,
    onOpenMemberSwitcher: () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    startPadding: Dp = 20.dp,
    endPadding: Dp = 8.dp,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stackSwitcherRow = maxWidth < 360.dp || fontScale >= 1.25f
        if (stackSwitcherRow) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = startPadding, end = endPadding, top = 4.dp, bottom = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        title()
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
                MemberSwitcherPill(
                    member = member,
                    onClick = onOpenMemberSwitcher,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(start = startPadding, end = endPadding, top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    title()
                    MemberSwitcherPill(
                        member = member,
                        onClick = onOpenMemberSwitcher,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}
