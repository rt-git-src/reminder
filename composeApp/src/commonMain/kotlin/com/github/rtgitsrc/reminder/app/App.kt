package com.github.rtgitsrc.reminder.app

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.github.rtgitsrc.glass.surface.GlassBackdrop
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour
import com.github.rtgitsrc.reminder.ui.editor.EditorScreen
import com.github.rtgitsrc.reminder.ui.editor.EditorViewModel
import com.github.rtgitsrc.reminder.ui.list.ListScreen
import com.github.rtgitsrc.reminder.ui.list.ListViewModel
import com.github.rtgitsrc.reminder.ui.navigation.EditorRoute
import com.github.rtgitsrc.reminder.ui.navigation.ListRoute
import com.github.rtgitsrc.reminder.ui.navigation.SettingsRoute
import com.github.rtgitsrc.reminder.ui.platform.LocalPermissionUi
import com.github.rtgitsrc.reminder.ui.settings.SettingsScreen
import com.github.rtgitsrc.reminder.ui.settings.SettingsViewModel
import com.github.rtgitsrc.reminder.ui.theme.ReminderTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ReminderApp(
    initialEditorId: String? = null,
    editorEvents: Flow<String>? = null,
) {
    val settingsStore = koinInject<SettingsStore>()
    val actions = koinInject<ReminderActions>()
    val theme by settingsStore.themeColour.collectAsStateWithLifecycle(initialValue = ThemeColour.LAVENDER)
    val permissionUi = LocalPermissionUi.current

    LaunchedEffect(Unit) {
        actions.reconcileNow()
    }

    ReminderTheme(preset = theme) {
        GlassBackdrop {
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                val navController = rememberNavController()
                LaunchedEffect(initialEditorId) {
                    if (!initialEditorId.isNullOrBlank()) {
                        navController.navigate(EditorRoute(initialEditorId))
                    }
                }
                if (editorEvents != null) {
                    LaunchedEffect(editorEvents) {
                        editorEvents.collect { id ->
                            if (id.isNotBlank()) {
                                navController.navigate(EditorRoute(id)) { launchSingleTop = true }
                            }
                        }
                    }
                }
                NavHost(
                    navController = navController,
                    startDestination = ListRoute,
                    enterTransition = { fadeIn(tween(180)) },
                    exitTransition = { fadeOut(tween(140)) },
                    popEnterTransition = { fadeIn(tween(180)) },
                    popExitTransition = { fadeOut(tween(140)) },
                ) {
                    composable<ListRoute> {
                        val viewModel = koinViewModel<ListViewModel>()
                        val state by viewModel.state.collectAsStateWithLifecycle()
                        ListScreen(
                            state = state,
                            onCreate = { navController.navigate(EditorRoute()) },
                            onOpen = { id -> navController.navigate(EditorRoute(id)) },
                            onSettings = { navController.navigate(SettingsRoute) },
                            onCheckedChange = viewModel::setChecked,
                            onRepeat = viewModel::repeatNow,
                            onDelete = viewModel::delete,
                            onDeleteFinished = viewModel::deleteAllFinished,
                            onForeground = viewModel::onForeground,
                            onRetryScheduling = viewModel::retryScheduling,
                            onDismissError = viewModel::dismissError,
                        )
                    }
                    composable<EditorRoute> { entry ->
                        val route = entry.toRoute<EditorRoute>()
                        val viewModel = koinViewModel<EditorViewModel> {
                            parametersOf(route.id)
                        }
                        val state by viewModel.state.collectAsStateWithLifecycle()
                        EditorScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onTitleChange = viewModel::setTitle,
                            onNotesChange = viewModel::setNotes,
                            onDateChange = viewModel::setDate,
                            onTimeChange = viewModel::setTime,
                            onLevelChange = { level ->
                                if (viewModel.levelNeedsExactPermission(level)) {
                                    if (level == com.github.rtgitsrc.reminder.domain.model.Level.URGENT) {
                                        permissionUi.requestUrgentAlarm()
                                    } else permissionUi.requestExactAlarm()
                                }
                                viewModel.setLevel(level)
                            },
                            onOpenRepeat = viewModel::openRepeatPicker,
                            onCancelRepeat = viewModel::cancelRepeatPicker,
                            onConfirmRepeat = viewModel::confirmRepeatPicker,
                            onPickerUnit = viewModel::setPickerUnit,
                            onPickerInterval = viewModel::setPickerInterval,
                            onPickerWeekday = viewModel::togglePickerWeekday,
                            onPickerUntil = viewModel::setPickerUntil,
                            onSave = {
                                permissionUi.requestNotifications()
                                viewModel.save { navController.popBackStack() }
                            },
                            onDelete = {
                                viewModel.delete { navController.popBackStack() }
                            },
                            onReload = viewModel::reload,
                        )
                    }
                    composable<SettingsRoute> {
                        val viewModel = koinViewModel<SettingsViewModel>()
                        val state by viewModel.state.collectAsStateWithLifecycle()
                        SettingsScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onLevel = viewModel::setDefaultLevel,
                            onTheme = viewModel::setThemeColour,
                            onBackup = viewModel::backup,
                            onRestore = viewModel::restore,
                            onConsumeEvent = viewModel::consumeEvent,
                            suggestedBackupName = viewModel::suggestedBackupFileName,
                        )
                    }
                }
            }
        }
    }
}
