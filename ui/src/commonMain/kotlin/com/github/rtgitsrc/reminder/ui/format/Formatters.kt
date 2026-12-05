package com.github.rtgitsrc.reminder.ui.format

import androidx.compose.runtime.Composable
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.ui.resources.Res
import com.github.rtgitsrc.reminder.ui.resources.every_day
import com.github.rtgitsrc.reminder.ui.resources.every_hour
import com.github.rtgitsrc.reminder.ui.resources.every_n_days
import com.github.rtgitsrc.reminder.ui.resources.every_n_hours
import com.github.rtgitsrc.reminder.ui.resources.every_n_months_on_day
import com.github.rtgitsrc.reminder.ui.resources.every_n_weeks_on
import com.github.rtgitsrc.reminder.ui.resources.every_n_years_on
import com.github.rtgitsrc.reminder.ui.resources.month_long_april
import com.github.rtgitsrc.reminder.ui.resources.month_long_august
import com.github.rtgitsrc.reminder.ui.resources.month_long_december
import com.github.rtgitsrc.reminder.ui.resources.month_long_february
import com.github.rtgitsrc.reminder.ui.resources.month_long_january
import com.github.rtgitsrc.reminder.ui.resources.month_long_july
import com.github.rtgitsrc.reminder.ui.resources.month_long_june
import com.github.rtgitsrc.reminder.ui.resources.month_long_march
import com.github.rtgitsrc.reminder.ui.resources.month_long_may
import com.github.rtgitsrc.reminder.ui.resources.month_long_november
import com.github.rtgitsrc.reminder.ui.resources.month_long_october
import com.github.rtgitsrc.reminder.ui.resources.month_long_september
import com.github.rtgitsrc.reminder.ui.resources.month_short_april
import com.github.rtgitsrc.reminder.ui.resources.month_short_august
import com.github.rtgitsrc.reminder.ui.resources.month_short_december
import com.github.rtgitsrc.reminder.ui.resources.month_short_february
import com.github.rtgitsrc.reminder.ui.resources.month_short_january
import com.github.rtgitsrc.reminder.ui.resources.month_short_july
import com.github.rtgitsrc.reminder.ui.resources.month_short_june
import com.github.rtgitsrc.reminder.ui.resources.month_short_march
import com.github.rtgitsrc.reminder.ui.resources.month_short_may
import com.github.rtgitsrc.reminder.ui.resources.month_short_november
import com.github.rtgitsrc.reminder.ui.resources.month_short_october
import com.github.rtgitsrc.reminder.ui.resources.month_short_september
import com.github.rtgitsrc.reminder.ui.resources.monthly_on_day
import com.github.rtgitsrc.reminder.ui.resources.repeat_until
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_friday
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_monday
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_saturday
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_sunday
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_thursday
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_tuesday
import com.github.rtgitsrc.reminder.ui.resources.weekday_long_wednesday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_friday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_monday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_saturday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_sunday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_thursday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_tuesday
import com.github.rtgitsrc.reminder.ui.resources.weekday_short_wednesday
import com.github.rtgitsrc.reminder.ui.resources.weekly_on
import com.github.rtgitsrc.reminder.ui.resources.yearly_on
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.stringResource

@Composable
fun weekdayLong(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.MONDAY -> Res.string.weekday_long_monday
        DayOfWeek.TUESDAY -> Res.string.weekday_long_tuesday
        DayOfWeek.WEDNESDAY -> Res.string.weekday_long_wednesday
        DayOfWeek.THURSDAY -> Res.string.weekday_long_thursday
        DayOfWeek.FRIDAY -> Res.string.weekday_long_friday
        DayOfWeek.SATURDAY -> Res.string.weekday_long_saturday
        DayOfWeek.SUNDAY -> Res.string.weekday_long_sunday
    },
)

@Composable
fun weekdayShort(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.MONDAY -> Res.string.weekday_short_monday
        DayOfWeek.TUESDAY -> Res.string.weekday_short_tuesday
        DayOfWeek.WEDNESDAY -> Res.string.weekday_short_wednesday
        DayOfWeek.THURSDAY -> Res.string.weekday_short_thursday
        DayOfWeek.FRIDAY -> Res.string.weekday_short_friday
        DayOfWeek.SATURDAY -> Res.string.weekday_short_saturday
        DayOfWeek.SUNDAY -> Res.string.weekday_short_sunday
    },
)

@Composable
fun monthShort(month: Month): String = stringResource(
    when (month) {
        Month.JANUARY -> Res.string.month_short_january
        Month.FEBRUARY -> Res.string.month_short_february
        Month.MARCH -> Res.string.month_short_march
        Month.APRIL -> Res.string.month_short_april
        Month.MAY -> Res.string.month_short_may
        Month.JUNE -> Res.string.month_short_june
        Month.JULY -> Res.string.month_short_july
        Month.AUGUST -> Res.string.month_short_august
        Month.SEPTEMBER -> Res.string.month_short_september
        Month.OCTOBER -> Res.string.month_short_october
        Month.NOVEMBER -> Res.string.month_short_november
        Month.DECEMBER -> Res.string.month_short_december
    },
)

@Composable
fun monthLong(month: Month): String = stringResource(
    when (month) {
        Month.JANUARY -> Res.string.month_long_january
        Month.FEBRUARY -> Res.string.month_long_february
        Month.MARCH -> Res.string.month_long_march
        Month.APRIL -> Res.string.month_long_april
        Month.MAY -> Res.string.month_long_may
        Month.JUNE -> Res.string.month_long_june
        Month.JULY -> Res.string.month_long_july
        Month.AUGUST -> Res.string.month_long_august
        Month.SEPTEMBER -> Res.string.month_long_september
        Month.OCTOBER -> Res.string.month_long_october
        Month.NOVEMBER -> Res.string.month_long_november
        Month.DECEMBER -> Res.string.month_long_december
    },
)

@Composable
fun formatTime(time: LocalTime): String = localizedTime(time)

@Composable
fun formatLongDate(date: LocalDate): String = localizedDate(date, "EEEE, d MMMM")

/** e.g. "Mon, 14 Dec", with the year only when it differs from today's. */
@Composable
fun formatShortDate(date: LocalDate, showYear: Boolean): String = if (showYear) {
    localizedDate(date, "EEE, d MMM yyyy")
} else {
    localizedDate(date, "EEE, d MMM")
}

/** e.g. "3 Dec" or "3 Dec 2027" for until dates. */
@Composable
fun formatDayMonth(date: LocalDate, showYear: Boolean = true): String = if (showYear) {
    localizedDate(date, "d MMM yyyy")
} else {
    localizedDate(date, "d MMM")
}

@Composable
fun formatWeekdayList(days: Set<DayOfWeek>): String {
    val names = days.sortedBy { it.isoDayNumber }.map { weekdayShort(it) }
    return names.joinToString(", ")
}

@Composable
fun repeatSummary(rule: RepeatRule): String {
    val base = when (rule.unit) {
        RepeatUnit.HOURS -> if (rule.interval == 1) {
            stringResource(Res.string.every_hour)
        } else {
            stringResource(Res.string.every_n_hours, rule.interval)
        }

        RepeatUnit.DAYS -> if (rule.interval == 1) {
            stringResource(Res.string.every_day)
        } else {
            stringResource(Res.string.every_n_days, rule.interval)
        }

        RepeatUnit.WEEKS -> {
            val days = formatWeekdayList(rule.weekdays)
            if (rule.interval == 1) {
                stringResource(Res.string.weekly_on, days)
            } else {
                stringResource(Res.string.every_n_weeks_on, rule.interval, days)
            }
        }

        RepeatUnit.MONTHS -> {
            val day = rule.dayOfMonth ?: 1
            if (rule.interval == 1) {
                stringResource(Res.string.monthly_on_day, day)
            } else {
                stringResource(Res.string.every_n_months_on_day, rule.interval, day)
            }
        }

        RepeatUnit.YEARS -> {
            val monthDay = rule.monthDay
            val label = if (monthDay != null) {
                "${monthDay.day} ${monthShort(monthDay.month)}"
            } else {
                ""
            }
            if (rule.interval == 1) {
                stringResource(Res.string.yearly_on, label)
            } else {
                stringResource(Res.string.every_n_years_on, rule.interval, label)
            }
        }
    }
    val until = rule.until
    return if (until != null) {
        stringResource(Res.string.repeat_until, base, formatDayMonth(until))
    } else {
        base
    }
}
