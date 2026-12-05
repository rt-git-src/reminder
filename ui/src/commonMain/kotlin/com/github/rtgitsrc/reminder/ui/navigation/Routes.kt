package com.github.rtgitsrc.reminder.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object ListRoute

@Serializable
data class EditorRoute(val id: String = "")

@Serializable
data object SettingsRoute
