package com.github.rtgitsrc.reminder.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult
import com.github.rtgitsrc.reminder.domain.schedule.capabilityDowngradeReason
import com.github.rtgitsrc.reminder.ui.components.DimText
import com.github.rtgitsrc.reminder.ui.components.ErrorText
import com.github.rtgitsrc.reminder.ui.components.GlassField
import com.github.rtgitsrc.reminder.ui.components.RadioDot
import com.github.rtgitsrc.reminder.ui.components.SectionLabel
import com.github.rtgitsrc.reminder.ui.components.SelectableRow
import com.github.rtgitsrc.reminder.ui.components.WarnText
import com.github.rtgitsrc.reminder.ui.format.formatDayMonth
import com.github.rtgitsrc.reminder.ui.format.formatShortDate
import com.github.rtgitsrc.reminder.ui.format.formatTime
import com.github.rtgitsrc.reminder.ui.format.repeatSummary
import com.github.rtgitsrc.reminder.ui.glass.AppIcon
import com.github.rtgitsrc.reminder.ui.glass.GlassSurface
import com.github.rtgitsrc.reminder.ui.glass.Icon
import com.github.rtgitsrc.reminder.ui.platform.LocalPermissionUi
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.alert_level_label
import com.github.rtgitsrc.reminder.ui.resources.battery_note
import com.github.rtgitsrc.reminder.ui.resources.cancel
import com.github.rtgitsrc.reminder.ui.resources.confirm_delete
import com.github.rtgitsrc.reminder.ui.resources.date_label
import com.github.rtgitsrc.reminder.ui.resources.delete_reminder
import com.github.rtgitsrc.reminder.ui.resources.delete_reminder_message
import com.github.rtgitsrc.reminder.ui.resources.delete_reminder_title
import com.github.rtgitsrc.reminder.ui.resources.done
import com.github.rtgitsrc.reminder.ui.resources.editor_edit_title
import com.github.rtgitsrc.reminder.ui.resources.editor_new_title
import com.github.rtgitsrc.reminder.ui.resources.exact_alarm_warning
import com.github.rtgitsrc.reminder.ui.resources.level_important
import com.github.rtgitsrc.reminder.ui.resources.level_important_desc
import com.github.rtgitsrc.reminder.ui.resources.level_normal
import com.github.rtgitsrc.reminder.ui.resources.level_normal_desc
import com.github.rtgitsrc.reminder.ui.resources.level_urgent
import com.github.rtgitsrc.reminder.ui.resources.level_urgent_desc
import com.github.rtgitsrc.reminder.ui.resources.notes_label
import com.github.rtgitsrc.reminder.ui.resources.notes_placeholder
import com.github.rtgitsrc.reminder.ui.resources.notification_window_warning
import com.github.rtgitsrc.reminder.ui.resources.notifications_off
import com.github.rtgitsrc.reminder.ui.resources.open_settings
import com.github.rtgitsrc.reminder.ui.resources.past_time_hint
import com.github.rtgitsrc.reminder.ui.resources.reload_reminder
import com.github.rtgitsrc.reminder.ui.resources.reminder_changed
import com.github.rtgitsrc.reminder.ui.resources.reminder_missing
import com.github.rtgitsrc.reminder.ui.resources.repeat_label
import com.github.rtgitsrc.reminder.ui.resources.repeat_none
import com.github.rtgitsrc.reminder.ui.resources.save
import com.github.rtgitsrc.reminder.ui.resources.save_failed
import com.github.rtgitsrc.reminder.ui.resources.schedule_label
import com.github.rtgitsrc.reminder.ui.resources.scheduling_failed_warning
import com.github.rtgitsrc.reminder.ui.resources.series_ended_message
import com.github.rtgitsrc.reminder.ui.resources.time_label
import com.github.rtgitsrc.reminder.ui.resources.title_label
import com.github.rtgitsrc.reminder.ui.resources.title_placeholder
import com.github.rtgitsrc.reminder.ui.resources.title_required
import com.github.rtgitsrc.reminder.ui.resources.until_invalid
import com.github.rtgitsrc.reminder.ui.resources.urgent_unavailable_warning
import com.github.rtgitsrc.reminder.ui.resources.weekly_adjusted_hint
import com.github.rtgitsrc.reminder.ui.theme.LocalReminderColors
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onTimeChange: (LocalTime) -> Unit,
    onLevelChange: (Level) -> Unit,
    onOpenRepeat: () -> Unit,
    onCancelRepeat: () -> Unit,
    onConfirmRepeat: () -> Unit,
    onPickerUnit: (com.github.rtgitsrc.reminder.domain.model.RepeatUnit?) -> Unit,
    onPickerInterval: (Int) -> Unit,
    onPickerWeekday: (kotlinx.datetime.DayOfWeek) -> Unit,
    onPickerUntil: (LocalDate?) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onReload: () -> Unit,
) {
    val colors = LocalReminderColors.current
    val focusManager = LocalFocusManager.current
    val permissionUi = LocalPermissionUi.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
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
                        .clickable(onClick = onBack)
                        .padding(8.dp),
                )
                Text(
                    text = stringResource(
                        if (state.isNew) Res.string.editor_new_title else Res.string.editor_edit_title,
                    ),
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val canSave = !state.loading && state.title.trim().isNotEmpty() && !state.untilError
                Text(
                    text = stringResource(Res.string.save),
                    color = colors.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .alpha(if (canSave) 1f else 0.4f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = canSave && !state.saving, onClick = onSave)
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
                SectionLabel(stringResource(Res.string.title_label))
                GlassField(Modifier.fillMaxWidth(), minHeight = 64) {
                    BasicTextField(
                        value = state.title,
                        onValueChange = onTitleChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        textStyle = TextStyle(
                            color = colors.text,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        cursorBrush = SolidColor(colors.accent),
                        singleLine = false,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        decorationBox = { inner ->
                            if (state.title.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.title_placeholder),
                                    color = colors.textDim.copy(alpha = 0.7f),
                                    fontSize = 21.sp,
                                )
                            }
                            inner()
                        },
                    )
                }
                if (state.titleError) ErrorText(stringResource(Res.string.title_required))

                SectionLabel(stringResource(Res.string.notes_label))
                GlassField(Modifier.fillMaxWidth(), minHeight = 88) {
                    BasicTextField(
                        value = state.notes,
                        onValueChange = onNotesChange,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = colors.textDim, fontSize = 14.sp),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        decorationBox = { inner ->
                            if (state.notes.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.notes_placeholder),
                                    color = colors.textDim.copy(alpha = 0.7f),
                                    fontSize = 14.sp,
                                )
                            }
                            inner()
                        },
                    )
                }

                Spacer(Modifier.height(4.dp))
                SectionLabel(stringResource(Res.string.schedule_label))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScheduleTile(
                        modifier = Modifier.weight(1f),
                        icon = AppIcon.CALENDAR,
                        label = stringResource(Res.string.date_label),
                        value = formatShortDate(state.date, showYear = true),
                        onClick = { showDatePicker = true },
                    )
                    ScheduleTile(
                        modifier = Modifier.weight(1f),
                        icon = AppIcon.CLOCK,
                        label = stringResource(Res.string.time_label),
                        value = formatTime(state.time),
                        onClick = { showTimePicker = true },
                    )
                }

                GlassSurface(
                    Modifier.fillMaxWidth(),
                    cornerRadius = 24,
                    onClick = {
                        focusManager.clearFocus()
                        onOpenRepeat()
                    },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcon.REPEAT, tint = colors.accent, size = 21.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = stringResource(Res.string.repeat_label),
                            color = colors.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = state.repeat?.let { repeatSummary(it) }
                                ?: stringResource(Res.string.repeat_none),
                            color = colors.textDim,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(AppIcon.CHEVRON_RIGHT, tint = colors.textDim, size = 18.dp)
                    }
                }

                if (state.weekdayAdjusted) {
                    DimText(stringResource(Res.string.weekly_adjusted_hint, formatDayMonth(state.firstDate)))
                }
                if (state.pastTime) DimText(stringResource(Res.string.past_time_hint))
                if (state.untilError) ErrorText(stringResource(Res.string.until_invalid))

                Spacer(Modifier.height(4.dp))
                SectionLabel(stringResource(Res.string.alert_level_label))
                GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LevelOption(
                            level = Level.NORMAL,
                            label = stringResource(Res.string.level_normal),
                            description = stringResource(Res.string.level_normal_desc),
                            selected = state.level == Level.NORMAL,
                            onClick = { onLevelChange(Level.NORMAL) },
                        )
                        LevelOption(
                            level = Level.IMPORTANT,
                            label = stringResource(Res.string.level_important),
                            description = stringResource(Res.string.level_important_desc),
                            selected = state.level == Level.IMPORTANT,
                            onClick = { onLevelChange(Level.IMPORTANT) },
                        )
                        LevelOption(
                            level = Level.URGENT,
                            label = stringResource(Res.string.level_urgent),
                            description = stringResource(Res.string.level_urgent_desc),
                            selected = state.level == Level.URGENT,
                            onClick = { onLevelChange(Level.URGENT) },
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                DimText(stringResource(Res.string.battery_note), fontSize = 11)

                val capabilities = state.capabilities
                if (capabilities != null) {
                    if (!capabilities.notificationsAllowed) {
                        CapabilityWarning(
                            message = stringResource(Res.string.notifications_off),
                            action = stringResource(Res.string.open_settings),
                            onAction = { permissionUi.openAppSettings() },
                        )
                    } else {
                        val downgrade = capabilityDowngradeReason(state.level, capabilities)
                        if (downgrade != null && state.level != Level.NORMAL) {
                            val message = when (downgrade) {
                                com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.EXACT_ALARM_NOT_ALLOWED ->
                                    stringResource(Res.string.exact_alarm_warning)

                                com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.ALARM_KIT_UNAVAILABLE,
                                com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.ALARM_KIT_NOT_AUTHORIZED,
                                com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.TIME_SENSITIVE_DISABLED,
                                -> stringResource(Res.string.urgent_unavailable_warning)

                                else -> stringResource(Res.string.notifications_off)
                            }
                            CapabilityWarning(
                                message = message,
                                action = stringResource(Res.string.open_settings),
                                onAction = {
                                    if (downgrade == com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.EXACT_ALARM_NOT_ALLOWED) {
                                        permissionUi.requestExactAlarm()
                                    } else permissionUi.openAppSettings()
                                },
                            )
                        }
                    }
                }
                if (state.warning != null && capabilities?.notificationsAllowed != false &&
                    (capabilities == null || capabilityDowngradeReason(state.level, capabilities) == null)) {
                    val result = state.warning
                    val message = when (result) {
                        is SchedulingResult.Unscheduled -> when (result.reason) {
                            com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.NOTIFICATIONS_DISABLED ->
                                stringResource(Res.string.notifications_off)
                            com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason.NOTIFICATION_WINDOW_EXHAUSTED ->
                                stringResource(Res.string.notification_window_warning)
                            else -> stringResource(Res.string.scheduling_failed_warning)
                        }
                        is SchedulingResult.Fallback -> stringResource(Res.string.urgent_unavailable_warning)
                        else -> null
                    }
                    if (message != null) WarnText(message)
                }
                if (state.seriesEndedMessage) ErrorText(stringResource(Res.string.series_ended_message))
                if (state.saveFailed) ErrorText(stringResource(Res.string.save_failed))
                if (state.stale) {
                    ErrorText(stringResource(Res.string.reminder_changed))
                    TextButton(onClick = onReload, enabled = !state.saving) {
                        Text(stringResource(Res.string.reload_reminder))
                    }
                }
                if (state.missing) ErrorText(stringResource(Res.string.reminder_missing))

                Spacer(Modifier.height(8.dp))
                if (!state.isNew) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { showDeleteDialog = true }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcon.TRASH, tint = colors.error, size = 19.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(Res.string.delete_reminder),
                                color = colors.error,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        if (state.showRepeatPicker) {
            RepeatPickerOverlay(
                state = state,
                onCancel = onCancelRepeat,
                onDone = onConfirmRepeat,
                onUnit = onPickerUnit,
                onInterval = onPickerInterval,
                onWeekday = onPickerWeekday,
                onUntil = onPickerUntil,
            )
        }
    }

    if (showDatePicker) {
        val zone = TimeZone.UTC
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.atStartOfDayIn(zone).toEpochMilliseconds(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onDateChange(
                            Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date,
                        )
                    }
                    showDatePicker = false
                }) { Text(stringResource(Res.string.done), color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(Res.string.cancel), color = colors.accent)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = state.time.hour,
            initialMinute = state.time.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = colors.background,
            title = { Text(stringResource(Res.string.time_label), color = colors.text) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    onTimeChange(LocalTime(timeState.hour, timeState.minute))
                    showTimePicker = false
                }) { Text(stringResource(Res.string.done), color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(Res.string.cancel), color = colors.accent)
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.background,
            title = { Text(stringResource(Res.string.delete_reminder_title), color = colors.text) },
            text = { Text(stringResource(Res.string.delete_reminder_message), color = colors.textDim) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDelete()
                }) { Text(stringResource(Res.string.confirm_delete), color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(Res.string.cancel), color = colors.accent)
                }
            },
        )
    }
}

@Composable
private fun ScheduleTile(
    modifier: Modifier,
    icon: AppIcon,
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val colors = LocalReminderColors.current
    GlassSurface(
        modifier = modifier
            .heightIn(min = 74.dp),
        cornerRadius = 24,
        onClick = onClick,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, tint = colors.accent, size = 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(text = label, color = colors.textDim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                color = colors.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun LevelOption(
    level: Level,
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalReminderColors.current
    SelectableRow(selected = selected, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (level) {
                    Level.NORMAL -> AppIcon.BELL
                    Level.IMPORTANT -> AppIcon.INFO
                    Level.URGENT -> AppIcon.BOLT
                },
                tint = if (selected) colors.accent else colors.textDim,
                size = 21.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = colors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = description,
                    color = colors.textDim,
                    fontSize = 10.5.sp,
                )
            }
            RadioDot(selected = selected)
        }
    }
}

@Composable
private fun CapabilityWarning(message: String, action: String, onAction: () -> Unit) {
    val colors = LocalReminderColors.current
    GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 18) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcon.WARNING, tint = colors.warning, size = 18.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                color = colors.warning,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = action,
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onAction),
            )
        }
    }
}
