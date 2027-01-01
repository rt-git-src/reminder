package com.github.rtgitsrc.reminder.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.DimText
import com.github.rtgitsrc.glass.components.SectionLabel
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.surface.sceneBackground
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.ui.format.formatDayMonth
import com.github.rtgitsrc.reminder.ui.format.formatTime
import com.github.rtgitsrc.reminder.ui.format.repeatSummary
import com.github.rtgitsrc.reminder.ui.icons.ReminderIcons
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.cancel
import com.github.rtgitsrc.reminder.ui.resources.done
import com.github.rtgitsrc.reminder.ui.resources.ends
import com.github.rtgitsrc.reminder.ui.resources.every
import com.github.rtgitsrc.reminder.ui.resources.frequency
import com.github.rtgitsrc.reminder.ui.resources.interval
import com.github.rtgitsrc.reminder.ui.resources.never
import com.github.rtgitsrc.reminder.ui.resources.on_these_days
import com.github.rtgitsrc.reminder.ui.resources.repeat_at
import com.github.rtgitsrc.reminder.ui.resources.repeat_days
import com.github.rtgitsrc.reminder.ui.resources.repeat_hours
import com.github.rtgitsrc.reminder.ui.resources.repeat_months
import com.github.rtgitsrc.reminder.ui.resources.repeat_no_end
import com.github.rtgitsrc.reminder.ui.resources.repeat_none_option
import com.github.rtgitsrc.reminder.ui.resources.repeat_picker_done
import com.github.rtgitsrc.reminder.ui.resources.repeat_picker_headline
import com.github.rtgitsrc.reminder.ui.resources.repeat_picker_subtitle
import com.github.rtgitsrc.reminder.ui.resources.repeat_picker_title
import com.github.rtgitsrc.reminder.ui.resources.repeat_weeks
import com.github.rtgitsrc.reminder.ui.resources.repeat_years
import com.github.rtgitsrc.reminder.ui.resources.unit_day
import com.github.rtgitsrc.reminder.ui.resources.unit_days
import com.github.rtgitsrc.reminder.ui.resources.unit_hour
import com.github.rtgitsrc.reminder.ui.resources.unit_hours
import com.github.rtgitsrc.reminder.ui.resources.unit_month
import com.github.rtgitsrc.reminder.ui.resources.unit_months
import com.github.rtgitsrc.reminder.ui.resources.unit_week
import com.github.rtgitsrc.reminder.ui.resources.unit_weeks
import com.github.rtgitsrc.reminder.ui.resources.unit_year
import com.github.rtgitsrc.reminder.ui.resources.unit_years
import com.github.rtgitsrc.reminder.ui.resources.until_date
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_friday
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_monday
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_saturday
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_sunday
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_thursday
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_tuesday
import com.github.rtgitsrc.reminder.ui.resources.weekday_initial_wednesday
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RepeatPickerOverlay(
    state: EditorUiState,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    onUnit: (RepeatUnit?) -> Unit,
    onInterval: (Int) -> Unit,
    onWeekday: (DayOfWeek) -> Unit,
    onUntil: (LocalDate?) -> Unit,
) {
    val colors = LocalGlassColors.current
    var showUntilPicker by remember { mutableStateOf(false) }

    BackHandler(onBack = onCancel)

    Column(
        Modifier
            .fillMaxSize()
            .sceneBackground(colors)
            .padding(horizontal = 0.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.cancel),
                color = colors.accent,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCancel)
                    .padding(8.dp),
            )
            Text(
                text = stringResource(Res.string.repeat_picker_title),
                color = colors.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(Res.string.repeat_picker_done),
                color = colors.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onDone)
                    .padding(8.dp),
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.repeat_picker_headline),
                color = colors.text,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            DimText(stringResource(Res.string.repeat_picker_subtitle), fontSize = 13)
            Spacer(Modifier.height(14.dp))

            SectionLabel(stringResource(Res.string.frequency))
            GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                Column(Modifier.padding(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrequencyChip(Modifier.weight(1f), stringResource(Res.string.repeat_none_option), state.draftUnit == null) { onUnit(null) }
                        FrequencyChip(Modifier.weight(1f), stringResource(Res.string.repeat_hours), state.draftUnit == RepeatUnit.HOURS) {
                            onUnit(
                                RepeatUnit.HOURS
                            )
                        }
                        FrequencyChip(Modifier.weight(1f), stringResource(Res.string.repeat_days), state.draftUnit == RepeatUnit.DAYS) {
                            onUnit(
                                RepeatUnit.DAYS
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrequencyChip(Modifier.weight(1f), stringResource(Res.string.repeat_weeks), state.draftUnit == RepeatUnit.WEEKS) {
                            onUnit(
                                RepeatUnit.WEEKS
                            )
                        }
                        FrequencyChip(Modifier.weight(1f), stringResource(Res.string.repeat_months), state.draftUnit == RepeatUnit.MONTHS) {
                            onUnit(
                                RepeatUnit.MONTHS
                            )
                        }
                        FrequencyChip(Modifier.weight(1f), stringResource(Res.string.repeat_years), state.draftUnit == RepeatUnit.YEARS) {
                            onUnit(
                                RepeatUnit.YEARS
                            )
                        }
                    }
                }
            }

            val unit = state.draftUnit
            if (unit != null) {
                Spacer(Modifier.height(10.dp))
                SectionLabel(stringResource(Res.string.interval))
                GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.every),
                            color = colors.text,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        StepButton("−") { onInterval(state.draftInterval - 1) }
                        Box(
                            Modifier
                                .padding(horizontal = 8.dp)
                                .size(width = 72.dp, height = 46.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.matchParentSize()) {
                                drawRoundRect(
                                    color = colors.accentSoft,
                                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                )
                            }
                            Text(
                                text = state.draftInterval.toString(),
                                color = colors.accent,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        StepButton("+") { onInterval(state.draftInterval + 1) }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = unitLabel(unit, state.draftInterval),
                            color = colors.textDim,
                            fontSize = 14.sp,
                        )
                    }
                }

                if (unit == RepeatUnit.WEEKS) {
                    Spacer(Modifier.height(10.dp))
                    SectionLabel(stringResource(Res.string.on_these_days))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            WeekdayChip(
                                day = day,
                                selected = day in state.draftWeekdays,
                                modifier = Modifier.weight(1f),
                                onClick = { onWeekday(day) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                SectionLabel(stringResource(Res.string.ends))
                GlassSurface(
                    Modifier.fillMaxWidth(),
                    cornerRadius = 24,
                    onClick = { showUntilPicker = true },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.until_date),
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = state.draftUntil?.let { formatDayMonth(it) }
                                ?: stringResource(Res.string.never),
                            color = colors.textDim,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(GlassIcons.ChevronRight, tint = colors.textDim, size = 18.dp)
                    }
                }

                Spacer(Modifier.height(14.dp))
                val previewRule = RepeatRule(
                    unit = unit,
                    interval = state.draftInterval.coerceIn(1, 999),
                    localTime = state.time,
                    weekdays = if (unit == RepeatUnit.WEEKS) state.draftWeekdays else emptySet(),
                    dayOfMonth = null,
                    monthDay = null,
                    until = state.draftUntil,
                )
                GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(ReminderIcons.Repeat, tint = colors.accent, size = 20.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = repeatSummary(previewRule),
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            val untilText = state.draftUntil?.let { formatDayMonth(it) }
                                ?: stringResource(Res.string.repeat_no_end)
                            DimText(
                                stringResource(Res.string.repeat_at, formatTime(state.time)) +
                                        " · " + untilText,
                                fontSize = 13,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (showUntilPicker) {
        val zone = TimeZone.UTC
        val initial = state.draftUntil ?: state.date
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDayIn(zone).toEpochMilliseconds(),
        )
        DatePickerDialog(
            onDismissRequest = { showUntilPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onUntil(Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date)
                    }
                    showUntilPicker = false
                }) { Text(stringResource(Res.string.done), color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    onUntil(null)
                    showUntilPicker = false
                }) { Text(stringResource(Res.string.never), color = colors.accent) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun FrequencyChip(
    modifier: Modifier,
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(18.dp))
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawRoundRect(
                color = if (selected) colors.accentSoft else Color.Transparent,
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            )
        }
        Text(
            text = text,
            color = if (selected) colors.accent else colors.textDim,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun WeekdayChip(
    day: DayOfWeek,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val letter = stringResource(
        when (day) {
            DayOfWeek.MONDAY -> Res.string.weekday_initial_monday
            DayOfWeek.TUESDAY -> Res.string.weekday_initial_tuesday
            DayOfWeek.WEDNESDAY -> Res.string.weekday_initial_wednesday
            DayOfWeek.THURSDAY -> Res.string.weekday_initial_thursday
            DayOfWeek.FRIDAY -> Res.string.weekday_initial_friday
            DayOfWeek.SATURDAY -> Res.string.weekday_initial_saturday
            DayOfWeek.SUNDAY -> Res.string.weekday_initial_sunday
        },
    )
    Box(
        modifier = modifier
            .size(50.dp)
            .clip(RoundedCornerShape(18.dp))
            .semantics {
                this.selected = selected
                role = Role.Checkbox
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawRoundRect(
                color = if (selected) colors.accent else colors.glassFill,
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            )
        }
        Text(
            text = letter,
            color = if (selected) colors.onAccent else colors.textDim,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawRoundRect(
                color = colors.glassFill,
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
            )
        }
        Text(text = label, color = colors.accent, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun unitLabel(unit: RepeatUnit, interval: Int): String = stringResource(
    when (unit) {
        RepeatUnit.HOURS -> if (interval == 1) Res.string.unit_hour else Res.string.unit_hours
        RepeatUnit.DAYS -> if (interval == 1) Res.string.unit_day else Res.string.unit_days
        RepeatUnit.WEEKS -> if (interval == 1) Res.string.unit_week else Res.string.unit_weeks
        RepeatUnit.MONTHS -> if (interval == 1) Res.string.unit_month else Res.string.unit_months
        RepeatUnit.YEARS -> if (interval == 1) Res.string.unit_year else Res.string.unit_years
    },
)
