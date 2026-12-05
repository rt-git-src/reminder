package com.github.rtgitsrc.reminder.ui.format

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

internal expect fun localizedDate(date: LocalDate, pattern: String): String

@Composable
internal expect fun localizedTime(time: LocalTime): String
