package com.blodyblood.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

data class MorningLakeSceneryColors(
    val fadeTarget: Color,
    val sun: Color,
    val sunGlow: Color,
    val farHill: Color,
    val midHill: Color,
    val nearShore: Color,
    val pine: Color,
    val bird: Color,
    val waterLine: Color,
)

fun DrawScope.drawMorningLakeScenery(
    colors: MorningLakeSceneryColors,
    showBirds: Boolean = true,
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.80f

    val sunCenter = Offset(w * 0.805f, h * 0.45f)
    val sunRadius = (w * 0.048f).coerceAtMost(h * 0.16f)
    drawCircle(
        color = colors.sunGlow,
        radius = sunRadius * 1.45f,
        center = sunCenter,
    )
    drawCircle(
        color = colors.sun,
        radius = sunRadius,
        center = sunCenter,
    )

    if (showBirds) {
        drawBird(
            center = Offset(w * 0.175f, h * 0.25f),
            span = w * 0.042f,
            color = colors.bird,
        )
        drawBird(
            center = Offset(w * 0.23f, h * 0.17f),
            span = w * 0.030f,
            color = colors.bird.copy(alpha = 0.8f),
        )
    }

    val farLeft = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, h * 0.34f)
        cubicTo(w * 0.10f, h * 0.26f, w * 0.24f, h * 0.52f, w * 0.44f, horizonY)
        close()
    }
    drawPath(farLeft, color = colors.farHill)

    val farRight = Path().apply {
        moveTo(w * 0.56f, horizonY)
        cubicTo(w * 0.72f, h * 0.56f, w * 0.88f, h * 0.26f, w, h * 0.32f)
        lineTo(w, horizonY)
        close()
    }
    drawPath(farRight, color = colors.farHill)

    val midLeft = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, h * 0.45f)
        cubicTo(w * 0.12f, h * 0.43f, w * 0.25f, h * 0.66f, w * 0.39f, horizonY)
        close()
    }
    drawPath(midLeft, color = colors.midHill)

    val midRight = Path().apply {
        moveTo(w * 0.61f, horizonY)
        cubicTo(w * 0.74f, h * 0.68f, w * 0.88f, h * 0.40f, w, h * 0.43f)
        lineTo(w, horizonY)
        close()
    }
    drawPath(midRight, color = colors.midHill)

    val nearLeft = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, h * 0.58f)
        cubicTo(w * 0.09f, h * 0.60f, w * 0.19f, h * 0.74f, w * 0.30f, horizonY)
        close()
    }
    drawPath(nearLeft, color = colors.nearShore)

    val nearRight = Path().apply {
        moveTo(w * 0.72f, horizonY)
        cubicTo(w * 0.83f, h * 0.73f, w * 0.92f, h * 0.58f, w, h * 0.58f)
        lineTo(w, horizonY)
        close()
    }
    drawPath(nearRight, color = colors.nearShore)

    drawPineTree(Offset(w * 0.025f, h * 0.67f), height = h * 0.26f, color = colors.pine)
    drawPineTree(Offset(w * 0.068f, h * 0.71f), height = h * 0.20f, color = colors.pine.copy(alpha = 0.88f))
    drawPineTree(Offset(w * 0.975f, h * 0.66f), height = h * 0.26f, color = colors.pine)
    drawPineTree(Offset(w * 0.945f, h * 0.71f), height = h * 0.19f, color = colors.pine.copy(alpha = 0.85f))

    val fadeStart = horizonY - h * 0.06f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, colors.fadeTarget),
            startY = fadeStart,
            endY = h,
        ),
        topLeft = Offset(0f, fadeStart),
        size = Size(w, h - fadeStart),
    )

    val strokeWidth = 1.6.dp.toPx()
    drawLine(
        color = colors.waterLine,
        start = Offset(w * 0.10f, horizonY + h * 0.055f),
        end = Offset(w * 0.22f, horizonY + h * 0.055f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = colors.waterLine.copy(alpha = 0.72f),
        start = Offset(w * 0.15f, horizonY + h * 0.105f),
        end = Offset(w * 0.26f, horizonY + h * 0.105f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = colors.waterLine,
        start = Offset(w * 0.71f, horizonY + h * 0.055f),
        end = Offset(w * 0.88f, horizonY + h * 0.055f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = colors.waterLine.copy(alpha = 0.72f),
        start = Offset(w * 0.76f, horizonY + h * 0.105f),
        end = Offset(w * 0.84f, horizonY + h * 0.105f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawBird(center: Offset, span: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x - span * 0.5f, center.y)
        quadraticTo(center.x - span * 0.2f, center.y - span * 0.28f, center.x, center.y + span * 0.14f)
        quadraticTo(center.x + span * 0.2f, center.y - span * 0.28f, center.x + span * 0.5f, center.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawPineTree(base: Offset, height: Float, color: Color) {
    val halfW = height * 0.26f
    val path = Path().apply {
        moveTo(base.x, base.y - height)
        lineTo(base.x - halfW * 0.65f, base.y - height * 0.52f)
        lineTo(base.x - halfW * 0.35f, base.y - height * 0.52f)
        lineTo(base.x - halfW, base.y)
        lineTo(base.x + halfW, base.y)
        lineTo(base.x + halfW * 0.35f, base.y - height * 0.52f)
        lineTo(base.x + halfW * 0.65f, base.y - height * 0.52f)
        close()
    }
    drawPath(path = path, color = color)
}
