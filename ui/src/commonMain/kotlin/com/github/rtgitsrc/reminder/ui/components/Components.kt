package com.github.rtgitsrc.reminder.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.reminder.ui.glass.AppIcon
import com.github.rtgitsrc.reminder.ui.glass.GlassSurface
import com.github.rtgitsrc.reminder.ui.glass.Icon
import com.github.rtgitsrc.reminder.ui.theme.LocalReminderColors

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalReminderColors.current.textDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
    )
}

@Composable
fun GlassCheckbox(
    checked: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onCheckedChange: () -> Unit,
) {
    val colors = LocalReminderColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .size(22.dp)
            .semantics {
                this.contentDescription = contentDescription
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .clip(shape)
            .then(
                if (checked) Modifier else Modifier,
            )
            .clickable(
                onClickLabel = contentDescription,
                role = Role.Checkbox,
                onClick = onCheckedChange,
            ),
    ) {
        Canvas(Modifier.size(22.dp)) {
            val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            if (checked) {
                drawRoundRect(
                    color = colors.accentSoft,
                    cornerRadius = corner,
                    size = size,
                )
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(0.5f, 0.5f),
                    size = Size(size.width - 1f, size.height - 1f),
                    cornerRadius = corner,
                    style = Stroke(width = 1.5f),
                )
                val path = Path().apply {
                    moveTo(size.width * 0.24f, size.height * 0.52f)
                    lineTo(size.width * 0.43f, size.height * 0.70f)
                    lineTo(size.width * 0.77f, size.height * 0.31f)
                }
                drawPath(
                    path,
                    color = colors.accent,
                    style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            } else {
                drawRoundRect(
                    color = colors.textDim,
                    topLeft = Offset(0.5f, 0.5f),
                    size = Size(size.width - 1f, size.height - 1f),
                    cornerRadius = corner,
                    style = Stroke(width = 1.5f),
                )
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: AppIcon? = null,
    onClick: () -> Unit,
) {
    val colors = LocalReminderColors.current
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (enabled) colors.accent else colors.textDim.copy(alpha = 0.25f))
            .then(
                if (enabled) {
                    Modifier
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, tint = colors.onAccent, size = 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = colors.onAccent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun GlassPillButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalReminderColors.current
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accentSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun IconGlassButton(
    icon: AppIcon,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalReminderColors.current
    GlassSurface(modifier = modifier, cornerRadius = 19) {
        Box(
            Modifier
                .size(50.dp)
                .semantics { this.contentDescription = contentDescription }
                .clickable(onClickLabel = contentDescription, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, tint = colors.text, size = 22.dp)
        }
    }
}

@Composable
fun SelectableRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalReminderColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        content()
    }
}

@Composable
fun RadioDot(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalReminderColors.current
    Canvas(modifier.size(16.dp)) {
        val style = Stroke(width = 1.5.dp.toPx())
        drawCircle(
            color = if (selected) colors.accent else colors.textDim,
            radius = size.minDimension / 2f - 1f,
            style = style,
        )
        if (selected) {
            drawCircle(color = colors.accent, radius = size.minDimension / 4f)
        }
    }
}

@Composable
fun GlassField(
    modifier: Modifier = Modifier,
    minHeight: Int = 64,
    content: @Composable () -> Unit,
) {
    GlassSurface(modifier = modifier.heightIn(min = minHeight.dp), cornerRadius = 24) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            content()
        }
    }
}

@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalReminderColors.current.error,
        fontSize = 12.sp,
    )
}

@Composable
fun WarnText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalReminderColors.current.warning,
        fontSize = 12.sp,
    )
}

@Composable
fun DimText(text: String, modifier: Modifier = Modifier, fontSize: Int = 12) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalReminderColors.current.textDim,
        fontSize = fontSize.sp,
    )
}

@Composable
fun HSpacer(width: Int) {
    Spacer(Modifier.width(width.dp))
}

@Composable
fun VSpacer(height: Int) {
    Spacer(Modifier.height(height.dp))
}
