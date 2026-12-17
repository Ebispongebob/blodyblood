package com.blodyblood.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.theme.CardShape
import com.blodyblood.app.ui.theme.LocalBlodyColors

@Composable
fun BlodyCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = BlodySpacing.CardPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    val blodyColors = LocalBlodyColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = blodyColors.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, blodyColors.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = if (blodyColors.isDark) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}
