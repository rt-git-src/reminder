package com.github.rtgitsrc.reminder.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.github.rtgitsrc.reminder.ui.theme.LocalReminderColors
import com.github.rtgitsrc.reminder.ui.theme.ReminderColors

/**
 * Battery-friendly "liquid glass" styling (SPEC §11.2): static radial
 * gradient blobs, translucent fills, hairline gradient borders and a subtle
 * top shine. No blur, no looping animation.
 */
fun Modifier.glassBackground(
    colors: ReminderColors,
    shape: Shape = RectangleShape,
): Modifier = this
    .clip(shape)
    .background(colors.glassFill, shape)
    .background(
        Brush.verticalGradient(
            listOf(colors.glassShineTop, colors.glassShineBottom),
        ),
        shape,
    )
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            colors = listOf(colors.glassBorderTop, colors.glassBorderBottom),
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Int = 24,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    Box(
        modifier = modifier
            .glassBackground(LocalReminderColors.current, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

/** The static background every screen draws once behind its content. */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalReminderColors.current
    Box(
        modifier
            .fillMaxSize()
            .sceneBackground(colors),
    ) {
        content()
    }
}

fun Modifier.sceneBackground(colors: ReminderColors): Modifier = drawWithCache {
    val primary = Brush.radialGradient(
        listOf(colors.blobPrimary, Color.Transparent),
        center = Offset(size.width * 0.9f, size.height * 0.19f),
        radius = size.width * 0.85f,
    )
    val secondary = Brush.radialGradient(
        listOf(colors.blobSecondary, Color.Transparent),
        center = Offset(size.width * 0.05f, size.height * 0.69f),
        radius = size.width * 0.95f,
    )
    onDrawBehind {
        drawRect(colors.background)
        drawRect(primary)
        drawRect(secondary)
    }
}

@Composable
fun glassModifier(cornerRadius: Int = 24): Modifier = Modifier.glassBackground(
    LocalReminderColors.current,
    RoundedCornerShape(cornerRadius.dp),
)
