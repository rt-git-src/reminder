package com.github.rtgitsrc.reminder.ui.alarm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import com.github.rtgitsrc.reminder.ui.components.ErrorText
import com.github.rtgitsrc.reminder.ui.format.formatLongDate
import com.github.rtgitsrc.reminder.ui.format.formatTime
import com.github.rtgitsrc.reminder.ui.glass.AppIcon
import com.github.rtgitsrc.reminder.ui.glass.GlassSurface
import com.github.rtgitsrc.reminder.ui.glass.Icon
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.alarm_repeat
import com.github.rtgitsrc.reminder.ui.resources.alarm_urgent
import com.github.rtgitsrc.reminder.ui.resources.done
import com.github.rtgitsrc.reminder.ui.resources.in_one_hour
import com.github.rtgitsrc.reminder.ui.resources.private_reminder
import com.github.rtgitsrc.reminder.ui.resources.save_failed
import com.github.rtgitsrc.reminder.ui.resources.tomorrow
import com.github.rtgitsrc.reminder.ui.resources.unlock_details
import com.github.rtgitsrc.reminder.ui.theme.LocalReminderColors
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

@Composable
fun AlarmScreen(
    reminder: Reminder,
    zone: TimeZone,
    onDone: () -> Unit,
    onInOneHour: () -> Unit,
    onTomorrow: () -> Unit,
    onRepeat: () -> Unit,
    contentHidden: Boolean = false,
    error: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val actionHeight = maxHeight * 0.6f
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            AlarmDetails(
                reminder, zone, contentHidden,
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            )
            // Actions remain separate from long content. They can themselves scroll
            // on very short screens or with unusually large accessibility text.
            Column(Modifier.fillMaxWidth().heightIn(max = actionHeight).verticalScroll(rememberScrollState())) {
                if (error) ErrorText(stringResource(Res.string.save_failed))
                if (reminder.repeat != null) {
                    AlarmAction(stringResource(Res.string.alarm_repeat), AppIcon.REPEAT, true, onRepeat)
                } else {
                    AlarmAction(stringResource(Res.string.done), AppIcon.CHECK, true, onDone)
                    Spacer(Modifier.height(16.dp))
                    AlarmAction(stringResource(Res.string.in_one_hour), AppIcon.CLOCK, false, onInOneHour)
                    Spacer(Modifier.height(16.dp))
                    AlarmAction(stringResource(Res.string.tomorrow), AppIcon.CALENDAR, false, onTomorrow)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AlarmDetails(reminder: Reminder, zone: TimeZone, hidden: Boolean, modifier: Modifier) {
    val colors = LocalReminderColors.current
    val local = reminder.effectiveTime.toLocalDateTime(zone)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(16.dp))
        Box(Modifier.clip(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                drawRoundRect(colors.accentSoft, cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()))
            }
            Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcon.BOLT, tint = colors.urgent, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.alarm_urgent), color = colors.urgent,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(formatTime(local.time), color = colors.text, fontSize = 64.sp)
        Spacer(Modifier.height(6.dp))
        Text(formatLongDate(local.date), color = colors.textDim, fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))
        Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(colors.accent.copy(alpha = 0.12f))
                drawCircle(colors.accentSoft, radius = 66.dp.toPx())
            }
            Icon(AppIcon.BELL, tint = colors.accent, size = 54.dp)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            if (hidden) stringResource(Res.string.private_reminder) else reminder.title,
            color = colors.text, fontSize = 33.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        val note = if (hidden) stringResource(Res.string.unlock_details)
            else reminder.notes.lineSequence().firstOrNull()?.trim().orEmpty()
        if (note.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(note, color = colors.textDim, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AlarmAction(text: String, icon: AppIcon, primary: Boolean, onClick: () -> Unit) {
    val colors = LocalReminderColors.current
    val tint = if (primary) colors.onAccent else colors.text
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, tint = tint, size = 20.dp)
            Text(text, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center)
            Spacer(Modifier.width(20.dp))
        }
    }
    val modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
    if (primary) {
        Box(modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)) {
            Canvas(Modifier.matchParentSize()) {
                drawRoundRect(colors.accent, cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()))
            }
            content()
        }
    } else {
        GlassSurface(modifier, cornerRadius = 18, onClick = onClick) { content() }
    }
}
