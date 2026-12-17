package com.blodyblood.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.blodyblood.app.ui.theme.LocalBlodyColors
import com.blodyblood.app.ui.theme.StatusKind

@Composable
fun StatusChip(
    kind: StatusKind,
    modifier: Modifier = Modifier,
    text: String = kind.label,
    showDot: Boolean = true,
    useCheckIconForNormal: Boolean = false,
) {
    val colors = LocalBlodyColors.current.statusPalette.colorsFor(kind)
    Row(
        modifier = modifier
            .background(colors.container, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (useCheckIconForNormal && kind == StatusKind.NORMAL) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier.size(14.dp),
            )
        } else if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(colors.dot, CircleShape),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.text,
        )
    }
}

@Composable
fun StatusLabel(
    kind: StatusKind,
    modifier: Modifier = Modifier,
    text: String = kind.label,
    textColor: Color = LocalBlodyColors.current.statusPalette.colorsFor(kind).text,
    containerColor: Color = LocalBlodyColors.current.statusPalette.colorsFor(kind).container,
) {
    Text(
        text = text,
        modifier = modifier
            .background(containerColor, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = textColor,
    )
}
