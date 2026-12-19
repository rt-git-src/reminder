package com.github.rtgitsrc.reminder.ui.list

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.IconGlassButton
import com.github.rtgitsrc.glass.components.PrimaryButton
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.reminder.ui.icons.ReminderIcons
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.app_name
import com.github.rtgitsrc.reminder.ui.resources.create_reminder
import com.github.rtgitsrc.reminder.ui.resources.empty_line_one
import com.github.rtgitsrc.reminder.ui.resources.empty_line_two
import com.github.rtgitsrc.reminder.ui.resources.empty_tagline
import com.github.rtgitsrc.reminder.ui.resources.empty_title
import com.github.rtgitsrc.reminder.ui.resources.settings
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@Composable
fun EmptyState(
    onSettings: () -> Unit,
    onCreate: () -> Unit,
    today: LocalDate?,
) {
    val colors = LocalGlassColors.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.app_name),
                    color = colors.text,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.empty_tagline),
                    color = colors.textDim,
                    fontSize = 14.sp,
                )
            }
            IconGlassButton(
                icon = GlassIcons.Gear,
                contentDescription = stringResource(Res.string.settings),
                onClick = onSettings,
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyIllustration()
            Spacer(Modifier.height(44.dp))
            Text(
                text = stringResource(Res.string.empty_title),
                color = colors.text,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.empty_line_one),
                color = colors.textDim,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(Res.string.empty_line_two),
                color = colors.textDim,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(34.dp))
            PrimaryButton(
                text = stringResource(Res.string.create_reminder),
                modifier = Modifier.fillMaxWidth(0.78f),
                leadingIcon = GlassIcons.Plus,
                onClick = onCreate,
            )
        }
    }
}

@Composable
private fun EmptyIllustration() {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .width(230.dp)
            .height(190.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier
                .width(206.dp)
                .height(167.dp)
                .rotate(-10f),
            cornerRadius = 28,
        ) {
            Column(Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            drawRoundRect(
                                color = colors.accentSoft,
                                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                            )
                        }
                        Icon(
                            GlassIcons.Check,
                            tint = colors.accent,
                            size = 18.dp,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Line(100.dp, colors.accent.copy(alpha = 0.45f))
                        Spacer(Modifier.height(8.dp))
                        Line(71.dp, colors.accent.copy(alpha = 0.2f))
                    }
                }
                Spacer(Modifier.height(28.dp))
                Line(145.dp, colors.accent.copy(alpha = 0.18f))
                Spacer(Modifier.height(12.dp))
                Line(113.dp, colors.accent.copy(alpha = 0.12f))
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 6.dp)
                .size(74.dp)
                .clip(RoundedCornerShape(25.dp)),
        ) {
            GlassSurface(Modifier.matchParentSize(), cornerRadius = 25) {
                Icon(
                    ReminderIcons.Bell,
                    tint = colors.accent,
                    size = 30.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

@Composable
private fun Line(width: androidx.compose.ui.unit.Dp, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier
            .width(width)
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp)),
    ) {
        Canvas(Modifier.matchParentSize()) { drawRect(color) }
    }
}
