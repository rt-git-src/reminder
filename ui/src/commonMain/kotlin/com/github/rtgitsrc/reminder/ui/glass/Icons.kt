package com.github.rtgitsrc.reminder.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppIcon {
    BELL, BOLT, REPEAT, GEAR, PLUS, CHECK, CLOCK, CALENDAR, CHEVRON_RIGHT,
    WARNING, UPLOAD, DOWNLOAD, TRASH, INFO,
}

/**
 * Hand-drawn stroke icons so the shared UI does not depend on a
 * platform-specific icon set.
 */
@Composable
fun Icon(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    size: Dp = 24.dp,
) {
    val color = if (tint == Color.Unspecified) {
        com.github.rtgitsrc.reminder.ui.theme.LocalReminderColors.current.text
    } else {
        tint
    }
    Canvas(modifier.size(size)) {
        val scale = this.size.minDimension / 24f
        drawIcon(icon, color, scale)
    }
}

private fun DrawScope.stroke(scale: Float) =
    Stroke(width = 1.7f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.line(
    x1: Float, y1: Float, x2: Float, y2: Float,
    color: Color, scale: Float,
) = drawLine(
    color = color,
    start = Offset(x1 * scale, y1 * scale),
    end = Offset(x2 * scale, y2 * scale),
    strokeWidth = 1.7f * scale,
    cap = StrokeCap.Round,
)

private fun DrawScope.drawIcon(icon: AppIcon, color: Color, scale: Float) {
    val stroke = stroke(scale)
    fun p(vararg points: Float): Path = Path().apply {
        moveTo(points[0] * scale, points[1] * scale)
        var index = 2
        while (index < points.size) {
            lineTo(points[index] * scale, points[index + 1] * scale)
            index += 2
        }
    }

    when (icon) {
        AppIcon.BELL -> {
            drawPath(
                p(6f, 16f, 18f, 16f, 16.5f, 13f, 16.5f, 9.5f, 12f, 5f, 7.5f, 9.5f, 7.5f, 13f, 6f, 16f),
                color, style = stroke,
            )
            line(10f, 19.5f, 14f, 19.5f, color, scale)
            line(12f, 2.5f, 12f, 4.5f, color, scale)
        }

        AppIcon.BOLT -> drawPath(
            p(13f, 2f, 5f, 14f, 11f, 14f, 10f, 22f, 19f, 9f, 13f, 9f, 14f, 2f),
            color, style = stroke,
        )

        AppIcon.REPEAT -> {
            drawPath(p(17f, 2f, 21f, 6f, 17f, 10f), color, style = stroke)
            drawPath(p(3f, 10f, 7f, 6f, 11f, 10f), color, style = stroke)
            val top = Path().apply {
                moveTo(21f * scale, 6f * scale)
                lineTo(7f * scale, 6f * scale)
            }
            drawPath(top, color, style = stroke)
            val bottom = Path().apply {
                moveTo(3f * scale, 18f * scale)
                lineTo(17f * scale, 18f * scale)
            }
            drawPath(bottom, color, style = stroke)
            line(3f, 18f, 3f, 15f, color, scale)
            line(21f, 6f, 21f, 9f, color, scale)
        }

        AppIcon.GEAR -> {
            drawCircle(color, radius = 3f * scale, center = Offset(12f * scale, 12f * scale), style = stroke)
            drawCircle(color, radius = 7.6f * scale, center = Offset(12f * scale, 12f * scale), style = stroke)
            val ticks = listOf(
                0f to -9.6f, 6.8f to -6.8f, 9.6f to 0f, 6.8f to 6.8f,
                0f to 9.6f, -6.8f to 6.8f, -9.6f to 0f, -6.8f to -6.8f,
            )
            ticks.forEach { (dx, dy) ->
                line(
                    12f + dx * 0.82f, 12f + dy * 0.82f,
                    12f + dx, 12f + dy, color, scale,
                )
            }
        }

        AppIcon.PLUS -> {
            line(12f, 5f, 12f, 19f, color, scale)
            line(5f, 12f, 19f, 12f, color, scale)
        }

        AppIcon.CHECK -> drawPath(p(5f, 12f, 9f, 16f, 19f, 6f), color, style = stroke)

        AppIcon.CLOCK -> {
            drawCircle(color, radius = 9f * scale, center = Offset(12f * scale, 12f * scale), style = stroke)
            drawPath(p(12f, 7f, 12f, 12f, 15f, 14f), color, style = stroke)
        }

        AppIcon.CALENDAR -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(3f * scale, 5f * scale),
                size = Size(18f * scale, 16f * scale),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * scale, 3f * scale),
                style = stroke,
            )
            line(7f, 2f, 7f, 8f, color, scale)
            line(17f, 2f, 17f, 8f, color, scale)
            line(3f, 11f, 21f, 11f, color, scale)
        }

        AppIcon.CHEVRON_RIGHT -> drawPath(p(9f, 5f, 16f, 12f, 9f, 19f), color, style = stroke)

        AppIcon.INFO -> {
            drawCircle(color, radius = 9f * scale, center = Offset(12f * scale, 12f * scale), style = stroke)
            line(12f, 7f, 12f, 14f, color, scale)
            drawCircle(color, radius = 0.9f * scale, center = Offset(12f * scale, 17f * scale))
        }

        AppIcon.WARNING -> {
            drawPath(p(12f, 3f, 2.5f, 20f, 21.5f, 20f, 12f, 3f), color, style = stroke)
            line(12f, 9f, 12f, 14f, color, scale)
            drawCircle(color, radius = 0.9f * scale, center = Offset(12f * scale, 17f * scale))
        }

        AppIcon.UPLOAD -> {
            line(12f, 16f, 12f, 3f, color, scale)
            drawPath(p(7f, 8f, 12f, 3f, 17f, 8f), color, style = stroke)
            drawPath(p(4f, 15f, 4f, 21f, 20f, 21f, 20f, 15f), color, style = stroke)
        }

        AppIcon.DOWNLOAD -> {
            line(12f, 3f, 12f, 16f, color, scale)
            drawPath(p(7f, 11f, 12f, 16f, 17f, 11f), color, style = stroke)
            drawPath(p(4f, 17f, 4f, 21f, 20f, 21f, 20f, 17f), color, style = stroke)
        }

        AppIcon.TRASH -> {
            line(4f, 6f, 20f, 6f, color, scale)
            drawPath(p(9f, 6f, 9f, 3f, 15f, 3f, 15f, 6f), color, style = stroke)
            drawPath(p(6f, 6f, 7f, 21f, 17f, 21f, 18f, 6f), color, style = stroke)
            line(10f, 10f, 10f, 17f, color, scale)
            line(14f, 10f, 14f, 17f, color, scale)
        }
    }
}
