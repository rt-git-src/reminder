package com.github.rtgitsrc.reminder.ui.format

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT

internal actual fun localizedDate(date: LocalDate, pattern: String): String =
    NSDateFormatter().apply {
        locale = NSLocale.currentLocale
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
        dateFormat = pattern
    }.stringFromDate(NSDate.dateWithTimeIntervalSince1970(date.toEpochDays() * 86400.0))

@Composable
internal actual fun localizedTime(time: LocalTime): String =
    NSDateFormatter().apply {
        locale = NSLocale.currentLocale
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
        timeStyle = NSDateFormatterShortStyle
    }.stringFromDate(NSDate.dateWithTimeIntervalSince1970(time.hour * 3600.0 + time.minute * 60.0))
