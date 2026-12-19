package com.github.rtgitsrc.reminder.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.DimText
import com.github.rtgitsrc.glass.components.RadioDot
import com.github.rtgitsrc.glass.components.SectionLabel
import com.github.rtgitsrc.glass.components.SelectableRow
import com.github.rtgitsrc.glass.icons.GlassIcon
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour
import com.github.rtgitsrc.reminder.ui.icons.ReminderIcons
import com.github.rtgitsrc.reminder.ui.platform.rememberCreateYamlLauncher
import com.github.rtgitsrc.reminder.ui.platform.rememberOpenYamlLauncher
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.about
import com.github.rtgitsrc.reminder.ui.resources.app_name
import com.github.rtgitsrc.reminder.ui.resources.applies_instantly
import com.github.rtgitsrc.reminder.ui.resources.back
import com.github.rtgitsrc.reminder.ui.resources.backup
import com.github.rtgitsrc.reminder.ui.resources.backup_desc
import com.github.rtgitsrc.reminder.ui.resources.backup_failed
import com.github.rtgitsrc.reminder.ui.resources.backup_limit
import com.github.rtgitsrc.reminder.ui.resources.backup_restore
import com.github.rtgitsrc.reminder.ui.resources.cancel
import com.github.rtgitsrc.reminder.ui.resources.default_alert_level
import com.github.rtgitsrc.reminder.ui.resources.level_important
import com.github.rtgitsrc.reminder.ui.resources.level_important_desc
import com.github.rtgitsrc.reminder.ui.resources.level_normal
import com.github.rtgitsrc.reminder.ui.resources.level_normal_desc
import com.github.rtgitsrc.reminder.ui.resources.level_urgent
import com.github.rtgitsrc.reminder.ui.resources.level_urgent_desc
import com.github.rtgitsrc.reminder.ui.resources.preset_lavender
import com.github.rtgitsrc.reminder.ui.resources.preset_mint
import com.github.rtgitsrc.reminder.ui.resources.preset_peach
import com.github.rtgitsrc.reminder.ui.resources.preset_rose
import com.github.rtgitsrc.reminder.ui.resources.preset_sand
import com.github.rtgitsrc.reminder.ui.resources.preset_sky
import com.github.rtgitsrc.reminder.ui.resources.restore
import com.github.rtgitsrc.reminder.ui.resources.restore_desc
import com.github.rtgitsrc.reminder.ui.resources.restore_failed
import com.github.rtgitsrc.reminder.ui.resources.restored
import com.github.rtgitsrc.reminder.ui.resources.saved_scheduling_failed
import com.github.rtgitsrc.reminder.ui.resources.settings
import com.github.rtgitsrc.reminder.ui.resources.theme_colour
import com.github.rtgitsrc.reminder.ui.resources.used_for_new
import com.github.rtgitsrc.reminder.ui.resources.version
import com.github.rtgitsrc.reminder.ui.theme.toGlassPalette
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onLevel: (Level) -> Unit,
    onTheme: (ThemeColour) -> Unit,
    onBackup: (String) -> Unit,
    onRestore: (String) -> Unit,
    onConsumeEvent: () -> Unit,
    suggestedBackupName: () -> String,
) {
    val colors = LocalGlassColors.current
    var snackbar by remember { mutableStateOf<String?>(null) }
    var showRestoreFailed by remember { mutableStateOf(false) }
    var snackbarKey by remember { mutableStateOf(0) }

    val createLauncher = rememberCreateYamlLauncher { handle ->
        if (handle != null) onBackup(handle)
    }
    val openLauncher = rememberOpenYamlLauncher { handle ->
        if (handle != null) onRestore(handle)
    }

    val event = state.event
    val restoredMessage = (event as? SettingsEvent.Restored)?.let {
        val summary = stringResource(Res.string.restored, it.added, it.updated)
        if (it.schedulingFailed) summary + "\n" + stringResource(Res.string.saved_scheduling_failed) else summary
    }
    val backupFailedMessage = stringResource(Res.string.backup_failed)
    val limitMessage = stringResource(Res.string.backup_limit)
    LaunchedEffect(event) {
        when (event) {
            is SettingsEvent.Restored -> snackbar = restoredMessage
            SettingsEvent.BackupFailed -> snackbar = backupFailedMessage
            SettingsEvent.RestoreFailed -> showRestoreFailed = true
            SettingsEvent.LimitExceeded -> snackbar = limitMessage
            null -> Unit
        }
        if (event != null) {
            onConsumeEvent()
            snackbarKey++
        }
    }

    LaunchedEffect(snackbarKey) {
        if (snackbar != null) {
            delay(3_500)
            snackbar = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.back),
                    color = colors.accent,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable(onClick = onBack),
                )
                Text(
                    text = stringResource(Res.string.settings),
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(40.dp))
            }

            SectionLabel(stringResource(Res.string.default_alert_level))
            GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsLevelRow(
                        level = Level.NORMAL,
                        label = stringResource(Res.string.level_normal),
                        description = stringResource(Res.string.level_normal_desc),
                        selected = state.defaultLevel == Level.NORMAL,
                        onClick = { onLevel(Level.NORMAL) },
                    )
                    SettingsLevelRow(
                        level = Level.IMPORTANT,
                        label = stringResource(Res.string.level_important),
                        description = stringResource(Res.string.level_important_desc),
                        selected = state.defaultLevel == Level.IMPORTANT,
                        onClick = { onLevel(Level.IMPORTANT) },
                    )
                    SettingsLevelRow(
                        level = Level.URGENT,
                        label = stringResource(Res.string.level_urgent),
                        description = stringResource(Res.string.level_urgent_desc),
                        selected = state.defaultLevel == Level.URGENT,
                        onClick = { onLevel(Level.URGENT) },
                    )
                }
            }
            DimText(stringResource(Res.string.used_for_new), fontSize = 11)

            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionLabel(stringResource(Res.string.theme_colour))
                Text(
                    text = themeLabel(state.themeColour),
                    color = colors.textDim,
                    fontSize = 12.sp,
                )
            }
            GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeColour.entries.take(3).forEach { preset ->
                            ThemeSwatch(
                                preset = preset,
                                selected = state.themeColour == preset,
                                modifier = Modifier.weight(1f),
                                onClick = { onTheme(preset) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeColour.entries.drop(3).forEach { preset ->
                            ThemeSwatch(
                                preset = preset,
                                selected = state.themeColour == preset,
                                modifier = Modifier.weight(1f),
                                onClick = { onTheme(preset) },
                            )
                        }
                    }
                }
            }
            DimText(stringResource(Res.string.applies_instantly), fontSize = 11)

            Spacer(Modifier.height(4.dp))
            SectionLabel(stringResource(Res.string.backup_restore))
            GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
                Column {
                    SettingsActionRow(
                        icon = GlassIcons.Upload,
                        title = stringResource(Res.string.backup),
                        description = stringResource(Res.string.backup_desc),
                        enabled = !state.busy,
                        onClick = { createLauncher(suggestedBackupName()) },
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 82.dp, end = 18.dp)
                            .height(1.dp)
                            .background(colors.textDim.copy(alpha = 0.12f)),
                    )
                    SettingsActionRow(
                        icon = GlassIcons.Download,
                        title = stringResource(Res.string.restore),
                        description = stringResource(Res.string.restore_desc),
                        enabled = !state.busy,
                        onClick = { openLauncher() },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            SectionLabel(stringResource(Res.string.about))
            GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 18) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 15.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ReminderIcons.Bell, tint = colors.accent, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(Res.string.app_name),
                        color = colors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(Res.string.version, state.version),
                        color = colors.textDim,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        snackbar?.let { message ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp, start = 24.dp, end = 24.dp),
            ) {
                GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 18) {
                    Text(
                        text = message,
                        color = colors.text,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }

    if (showRestoreFailed) {
        AlertDialog(
            onDismissRequest = { showRestoreFailed = false },
            containerColor = colors.background,
            title = { Text(stringResource(Res.string.restore), color = colors.text) },
            text = { Text(stringResource(Res.string.restore_failed), color = colors.textDim) },
            confirmButton = {
                TextButton(onClick = { showRestoreFailed = false }) {
                    Text(stringResource(Res.string.cancel), color = colors.accent)
                }
            },
        )
    }
}

@Composable
private fun SettingsLevelRow(
    level: Level,
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    SelectableRow(selected = selected, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (level) {
                    Level.NORMAL -> ReminderIcons.Bell
                    Level.IMPORTANT -> GlassIcons.Info
                    Level.URGENT -> ReminderIcons.Bolt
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
                Text(text = description, color = colors.textDim, fontSize = 10.5.sp)
            }
            RadioDot(selected = selected)
        }
    }
}

@Composable
private fun ThemeSwatch(
    preset: ThemeColour,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val name = themeLabel(preset)
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(80.dp)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier
                        .background(colors.accentSoft)
                        .border(1.5.dp, colors.accent, shape)
                } else {
                    Modifier
                },
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(50)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(color = preset.toGlassPalette().light.seed)
                }
                if (selected) {
                    Icon(GlassIcons.Check, tint = Color(0xFF30213F), size = 18.dp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = name,
                color = if (selected) colors.accent else colors.text,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: GlassIcon,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, tint = colors.accent, size = 23.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(text = description, color = colors.textDim, fontSize = 12.sp)
        }
        Icon(GlassIcons.ChevronRight, tint = colors.textDim, size = 18.dp)
    }
}

@Composable
private fun themeLabel(colour: ThemeColour): String = stringResource(
    when (colour) {
        ThemeColour.LAVENDER -> Res.string.preset_lavender
        ThemeColour.SKY -> Res.string.preset_sky
        ThemeColour.MINT -> Res.string.preset_mint
        ThemeColour.PEACH -> Res.string.preset_peach
        ThemeColour.ROSE -> Res.string.preset_rose
        ThemeColour.SAND -> Res.string.preset_sand
    },
)
