package com.github.rtgitsrc.reminder.ui.icons

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import com.github.rtgitsrc.glass.icons.GlassIcon
import com.github.rtgitsrc.glass.icons.glassLine
import com.github.rtgitsrc.glass.icons.glassPath
import com.github.rtgitsrc.glass.icons.glassStroke

object ReminderIcons {
    val Bell = GlassIcon { color, scale ->
        val stroke = glassStroke(scale)
        drawPath(
            glassPath(scale, 6f, 16f, 18f, 16f, 16.5f, 13f, 16.5f, 9.5f, 12f, 5f, 7.5f, 9.5f, 7.5f, 13f, 6f, 16f),
            color, style = stroke,
        )
        glassLine(10f, 19.5f, 14f, 19.5f, color, scale)
        glassLine(12f, 2.5f, 12f, 4.5f, color, scale)
    }

    val Bolt = GlassIcon { color, scale ->
        drawPath(
            glassPath(scale, 13f, 2f, 5f, 14f, 11f, 14f, 10f, 22f, 19f, 9f, 13f, 9f, 14f, 2f),
            color, style = glassStroke(scale),
        )
    }

    val Repeat = GlassIcon { color, scale ->
        val stroke = glassStroke(scale)
        drawPath(glassPath(scale, 17f, 2f, 21f, 6f, 17f, 10f), color, style = stroke)
        drawPath(glassPath(scale, 3f, 10f, 7f, 6f, 11f, 10f), color, style = stroke)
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
        glassLine(3f, 18f, 3f, 15f, color, scale)
        glassLine(21f, 6f, 21f, 9f, color, scale)
    }

    val Clock = GlassIcon { color, scale ->
        val stroke = glassStroke(scale)
        drawCircle(color, radius = 9f * scale, center = Offset(12f * scale, 12f * scale), style = stroke)
        drawPath(glassPath(scale, 12f, 7f, 12f, 12f, 15f, 14f), color, style = stroke)
    }

    val Calendar = GlassIcon { color, scale ->
        val stroke = glassStroke(scale)
        drawRoundRect(
            color = color,
            topLeft = Offset(3f * scale, 5f * scale),
            size = Size(18f * scale, 16f * scale),
            cornerRadius = CornerRadius(3f * scale, 3f * scale),
            style = stroke,
        )
        glassLine(7f, 2f, 7f, 8f, color, scale)
        glassLine(17f, 2f, 17f, 8f, color, scale)
        glassLine(3f, 11f, 21f, 11f, color, scale)
    }
}
