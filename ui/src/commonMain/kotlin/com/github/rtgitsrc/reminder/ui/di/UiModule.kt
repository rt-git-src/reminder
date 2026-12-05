package com.github.rtgitsrc.reminder.ui.di

import com.github.rtgitsrc.reminder.ui.alarm.AlarmViewModel
import com.github.rtgitsrc.reminder.ui.editor.EditorViewModel
import com.github.rtgitsrc.reminder.ui.list.ListViewModel
import com.github.rtgitsrc.reminder.ui.settings.SettingsViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val uiModule: Module = module {
    viewModel {
        ListViewModel(
            repository = get(),
            actions = get(),
            clock = get(),
            timeZones = get(),
            refreshBus = get(),
        )
    }
    viewModel { (id: String) ->
        EditorViewModel(
            reminderId = id,
            repository = get(),
            actions = get(),
            clock = get(),
            timeZones = get(),
            settings = get(),
        )
    }
    viewModel {
        SettingsViewModel(
            repository = get(),
            actions = get(),
            codec = get(),
            fileStore = get(),
            settings = get(),
            clock = get(),
            timeZones = get(),
            appInfo = get(),
        )
    }
    viewModel { (id: String, revision: String) ->
        AlarmViewModel(
            reminderId = id,
            expectedRevision = revision,
            repository = get(),
            actions = get(),
            clock = get(),
            timeZones = get(),
        )
    }
}
