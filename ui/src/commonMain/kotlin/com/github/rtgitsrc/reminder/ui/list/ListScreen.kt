package com.github.rtgitsrc.reminder.ui.list

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.GlassCheckbox
import com.github.rtgitsrc.glass.components.GlassPillButton
import com.github.rtgitsrc.glass.components.IconGlassButton
import com.github.rtgitsrc.glass.components.SectionLabel
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.reminder.domain.list.GroupLabel
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import com.github.rtgitsrc.reminder.domain.model.isPending
import com.github.rtgitsrc.reminder.ui.format.formatDayMonth
import com.github.rtgitsrc.reminder.ui.format.formatLongDate
import com.github.rtgitsrc.reminder.ui.format.formatShortDate
import com.github.rtgitsrc.reminder.ui.format.formatTime
import com.github.rtgitsrc.reminder.ui.format.repeatSummary
import com.github.rtgitsrc.reminder.ui.format.weekdayLong
import com.github.rtgitsrc.reminder.ui.icons.ReminderIcons
import com.github.rtgitsrc.reminder.ui.platform.LocalPermissionUi
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.action_rejected
import com.github.rtgitsrc.reminder.ui.resources.add_reminder
import com.github.rtgitsrc.reminder.ui.resources.app_name
import com.github.rtgitsrc.reminder.ui.resources.cancel
import com.github.rtgitsrc.reminder.ui.resources.confirm_delete
import com.github.rtgitsrc.reminder.ui.resources.delete_all_finished
import com.github.rtgitsrc.reminder.ui.resources.delete_all_message
import com.github.rtgitsrc.reminder.ui.resources.delete_all_title
import com.github.rtgitsrc.reminder.ui.resources.delete_reminder_message
import com.github.rtgitsrc.reminder.ui.resources.delete_reminder_title
import com.github.rtgitsrc.reminder.ui.resources.done
import com.github.rtgitsrc.reminder.ui.resources.finish_series
import com.github.rtgitsrc.reminder.ui.resources.group_finished
import com.github.rtgitsrc.reminder.ui.resources.group_pending
import com.github.rtgitsrc.reminder.ui.resources.group_today
import com.github.rtgitsrc.reminder.ui.resources.group_tomorrow
import com.github.rtgitsrc.reminder.ui.resources.list_reminder_changed
import com.github.rtgitsrc.reminder.ui.resources.mark_done
import com.github.rtgitsrc.reminder.ui.resources.mark_not_done
import com.github.rtgitsrc.reminder.ui.resources.no_title
import com.github.rtgitsrc.reminder.ui.resources.notification_window_warning
import com.github.rtgitsrc.reminder.ui.resources.notifications_off
import com.github.rtgitsrc.reminder.ui.resources.open_settings
import com.github.rtgitsrc.reminder.ui.resources.reminder_count
import com.github.rtgitsrc.reminder.ui.resources.reminder_count_one
import com.github.rtgitsrc.reminder.ui.resources.reminder_missing
import com.github.rtgitsrc.reminder.ui.resources.reopen_series
import com.github.rtgitsrc.reminder.ui.resources.repeat_action
import com.github.rtgitsrc.reminder.ui.resources.retry_scheduling
import com.github.rtgitsrc.reminder.ui.resources.save_failed
import com.github.rtgitsrc.reminder.ui.resources.saved_scheduling_failed
import com.github.rtgitsrc.reminder.ui.resources.series_ended_message
import com.github.rtgitsrc.reminder.ui.resources.settings
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

@Composable
fun ListScreen(
    state: ListUiState,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onCheckedChange: (Reminder, Boolean) -> Unit,
    onRepeat: (Reminder) -> Unit,
    onDelete: (Reminder) -> Unit,
    onDeleteFinished: () -> Unit,
    onForeground: () -> Unit,
    onRetryScheduling: () -> Unit,
    onDismissError: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val permissionUi = LocalPermissionUi.current
    var pendingDelete by remember { mutableStateOf<Reminder?>(null) }
    var confirmDeleteFinished by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) { onForeground() }

    Column(Modifier.fillMaxSize()) {
        if (state.schedulingFailed) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                com.github.rtgitsrc.glass.components.WarnText(stringResource(Res.string.saved_scheduling_failed))
                TextButton(onClick = onRetryScheduling) { Text(stringResource(Res.string.retry_scheduling)) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.allEmpty) {
                EmptyState(
                    onSettings = onSettings,
                    onCreate = onCreate,
                    today = state.today,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 8.dp,
                        bottom = 130.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        ListHeader(today = state.today, onSettings = onSettings)
                    }
                    if (state.notificationsOff) {
                        item { NotificationsOffBanner { permissionUi.openAppSettings() } }
                    }
                    if (state.notificationWindowExhausted) {
                        item {
                            com.github.rtgitsrc.glass.components.WarnText(
                                stringResource(Res.string.notification_window_warning),
                            )
                        }
                    }
                    for ((label, reminders) in state.groups) {
                        item(key = "header-$label") {
                            GroupHeader(
                                label = label,
                                count = reminders.size,
                                pendingCount = state.pendingCount,
                                onDeleteFinished = { confirmDeleteFinished = true },
                            )
                        }
                        items(reminders, key = { it.id }) { reminder ->
                            ReminderRowItem(
                                reminder = reminder,
                                now = state.now,
                                zone = state.timeZone,
                                warning = state.warnings[reminder.id],
                                onOpen = { onOpen(reminder.id) },
                                onCheckedChange = { checked -> onCheckedChange(reminder, checked) },
                                onRepeat = { onRepeat(reminder) },
                                onDeleteRequest = { pendingDelete = reminder },
                            )
                        }
                    }
                }
            }

            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 24.dp),
            ) {
                val description = stringResource(Res.string.add_reminder)
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClickLabel = description, onClick = onCreate)
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                        drawRoundRect(
                            color = colors.accent,
                            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                        )
                    }
                    Icon(GlassIcons.Plus, tint = colors.onAccent, size = 26.dp)
                }
            }
        }
    }

    state.mutationError?.let { error ->
        AlertDialog(
            onDismissRequest = onDismissError,
            text = {
                Text(
                    stringResource(
                        when (error) {
                            ListMutationError.STALE -> Res.string.list_reminder_changed
                            ListMutationError.MISSING -> Res.string.reminder_missing
                            ListMutationError.SERIES_ENDED -> Res.string.series_ended_message
                            ListMutationError.REJECTED -> Res.string.action_rejected
                            ListMutationError.FAILED -> Res.string.save_failed
                        }
                    )
                )
            },
            confirmButton = { TextButton(onClick = onDismissError) { Text(stringResource(Res.string.done)) } },
        )
    }

    pendingDelete?.let { reminder ->
        ConfirmDialog(
            title = stringResource(Res.string.delete_reminder_title),
            message = stringResource(Res.string.delete_reminder_message),
            confirm = stringResource(Res.string.confirm_delete),
            onConfirm = {
                pendingDelete = null
                onDelete(reminder)
            },
            onDismiss = { pendingDelete = null },
        )
    }

    if (confirmDeleteFinished) {
        val finishedCount = state.groups
            .firstOrNull { it.label == GroupLabel.Finished }
            ?.reminders?.size ?: 0
        ConfirmDialog(
            title = stringResource(Res.string.delete_all_title),
            message = stringResource(Res.string.delete_all_message, finishedCount),
            confirm = stringResource(Res.string.confirm_delete),
            onConfirm = {
                confirmDeleteFinished = false
                onDeleteFinished()
            },
            onDismiss = { confirmDeleteFinished = false },
        )
    }
}

@Composable
private fun ListHeader(today: kotlinx.datetime.LocalDate?, onSettings: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(Modifier.padding(bottom = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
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
                if (today != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatLongDate(today),
                        color = colors.textDim,
                        fontSize = 14.sp,
                    )
                }
            }
            IconGlassButton(
                icon = GlassIcons.Gear,
                contentDescription = stringResource(Res.string.settings),
                onClick = onSettings,
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun GroupHeader(
    label: GroupLabel,
    count: Int,
    pendingCount: Int,
    onDeleteFinished: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val text = when (label) {
        GroupLabel.Pending -> stringResource(Res.string.group_pending)
        GroupLabel.Today -> stringResource(Res.string.group_today)
        GroupLabel.Tomorrow -> stringResource(Res.string.group_tomorrow)
        is GroupLabel.Weekday -> weekdayLong(label.day).uppercase()
        is GroupLabel.Date -> formatShortDate(label.date, label.showYear).uppercase()
        GroupLabel.Finished -> stringResource(Res.string.group_finished)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(text)
        when (label) {
            GroupLabel.Pending -> Text(
                text = if (pendingCount == 1) {
                    stringResource(Res.string.reminder_count_one)
                } else {
                    stringResource(Res.string.reminder_count, pendingCount)
                },
                color = colors.textDim,
                fontSize = 12.sp,
            )

            GroupLabel.Finished -> Text(
                text = stringResource(Res.string.delete_all_finished),
                modifier = Modifier.clickable(onClick = onDeleteFinished),
                color = colors.error,
                fontSize = 12.sp,
            )

            else -> Unit
        }
    }
}

@Composable
private fun ReminderRowItem(
    reminder: Reminder,
    now: kotlin.time.Instant,
    zone: kotlinx.datetime.TimeZone,
    warning: com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult?,
    onOpen: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
    onRepeat: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onDeleteRequest()
            }
            false
        },
    )
    val colors = LocalGlassColors.current
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = isRtl,
        enableDismissFromEndToStart = !isRtl,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .graphicsLayer {
                        // Layer properties can also be queried before swipe anchors are laid out.
                        alpha = if (size.width > 0f && dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                            val offset = dismissState.requireOffset() * if (isRtl) -1f else 1f
                            (-offset / (size.width * 0.5f)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    }
                    .drawWithCache {
                        val radius = minOf(24.dp.toPx(), size.width / 2f, size.height / 2f)
                        val tilePath = Path()
                        onDrawWithContent {
                            // Cut out the moving glass tile, including its rounded trailing edge.
                            val offset = dismissState.requireOffset() * if (isRtl) -1f else 1f
                            tilePath.reset()
                            tilePath.addRoundRect(
                                RoundRect(
                                    left = offset,
                                    top = 0f,
                                    right = size.width + offset,
                                    bottom = size.height,
                                    cornerRadius = CornerRadius(radius),
                                ),
                            )
                            clipRect(left = (size.width + offset - radius).coerceIn(0f, size.width)) {
                                clipPath(tilePath, clipOp = ClipOp.Difference) {
                                    this@onDrawWithContent.drawContent()
                                }
                            }
                        }
                    }
                    .background(colors.error.copy(alpha = 0.18f)),
                contentAlignment = AbsoluteAlignment.CenterRight,
            ) {
                Icon(
                    GlassIcons.Trash,
                    tint = colors.error,
                    size = 22.dp,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        },
    ) {
        ReminderRow(
            reminder = reminder,
            now = now,
            zone = zone,
            warning = warning,
            onOpen = onOpen,
            onCheckedChange = onCheckedChange,
            onRepeat = onRepeat,
        )
    }
}

@Composable
private fun ReminderRow(
    reminder: Reminder,
    now: kotlin.time.Instant,
    zone: kotlinx.datetime.TimeZone,
    warning: com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult?,
    onOpen: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
    onRepeat: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val effective = reminder.effectiveTime
    val local = effective.toLocalDateTime(zone)
    val pending = reminder.isPending(now)
    val finished = reminder.finished
    val repeating = reminder.repeat != null
    val checkboxLabel = when {
        repeating && finished -> stringResource(Res.string.reopen_series)
        repeating -> stringResource(Res.string.finish_series)
        finished -> stringResource(Res.string.mark_not_done)
        else -> stringResource(Res.string.mark_done)
    }

    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24,
        onClick = onOpen,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            GlassCheckbox(
                checked = finished,
                contentDescription = checkboxLabel,
                modifier = Modifier.padding(end = 14.dp),
                onCheckedChange = { onCheckedChange(!finished) },
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = reminder.title.ifBlank { stringResource(Res.string.no_title) },
                        modifier = Modifier.weight(1f, fill = false),
                        color = if (finished) colors.textDim else colors.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (finished) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val firstNoteLine = reminder.notes.lineSequence().firstOrNull()?.trim().orEmpty()
                if (firstNoteLine.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = firstNoteLine,
                        color = colors.textDim,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                val timeText = if (pending || finished) {
                    "${formatDayMonth(local.date, showYear = false)} · ${formatTime(local.time)}"
                } else {
                    formatTime(local.time)
                }
                Text(
                    text = timeText,
                    color = if (pending) colors.error else colors.textDim,
                    fontSize = 12.sp,
                )
                val repeat = reminder.repeat
                if (repeat != null) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(ReminderIcons.Repeat, tint = colors.textDim, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = repeatSummary(repeat),
                            color = colors.textDim,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (pending) {
                            Spacer(Modifier.width(8.dp))
                            GlassPillButton(
                                text = stringResource(Res.string.repeat_action),
                                onClick = onRepeat,
                            )
                        }
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (reminder.level) {
                    Level.IMPORTANT -> Icon(GlassIcons.Info, tint = colors.accent, size = 19.dp)
                    Level.URGENT -> Icon(ReminderIcons.Bolt, tint = colors.error, size = 19.dp)
                    Level.NORMAL -> Unit
                }
                if (warning != null) {
                    Icon(GlassIcons.Warning, tint = colors.warning, size = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun NotificationsOffBanner(onOpenSettings: () -> Unit) {
    val colors = LocalGlassColors.current
    GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 20) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GlassIcons.Warning, tint = colors.warning, size = 18.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.notifications_off),
                color = colors.text,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(Res.string.open_settings),
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onOpenSettings),
            )
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalGlassColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.background,
        titleContentColor = colors.text,
        textContentColor = colors.textDim,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = colors.error, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel), color = colors.accent)
            }
        },
    )
}
