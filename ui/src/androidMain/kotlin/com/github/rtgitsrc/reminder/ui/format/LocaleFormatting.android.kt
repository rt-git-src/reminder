package com.github.rtgitsrc.reminder.ui.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal actual fun localizedDate(date: LocalDate, pattern: String): String =
    java.time.LocalDate.of(date.year, date.month.ordinal + 1, date.day)
        .format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

@Composable
internal actual fun localizedTime(time: LocalTime): String {
    val formatter = DateFormat.getTimeFormat(LocalContext.current)
    formatter.timeZone = TimeZone.getTimeZone("UTC")
    return formatter.format(Date((time.hour * 3600L + time.minute * 60L) * 1000L))
}
