package com.github.rtgitsrc.reminder.domain

import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.repeat.nextOccurrence
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class RecurrenceTest {

    private val berlin = TimeZone.of("Europe/Berlin")
    private val newYork = TimeZone.of("America/New_York")

    private fun local(date: String, time: String, zone: TimeZone = berlin): Instant =
        LocalDate.parse(date).atTime(LocalTime.parse(time)).toInstant(zone)

    private fun rule(
        unit: RepeatUnit,
        interval: Int = 1,
        time: LocalTime = LocalTime(9, 0),
        weekdays: Set<DayOfWeek> = emptySet(),
        dayOfMonth: Int? = null,
        monthDay: MonthDay? = null,
        until: LocalDate? = null,
    ) = RepeatRule(unit, interval, time, weekdays, dayOfMonth, monthDay, until)

    @Test
    fun hourlyUsesArithmeticAndSkipsMissedCycles() {
        val current = Instant.parse("2026-01-01T00:00:00Z")
        val after = Instant.parse("2026-01-01T05:00:00Z")
        val next = nextOccurrence(rule(RepeatUnit.HOURS, interval = 2), berlin, current, after)
        assertEquals(Instant.parse("2026-01-01T06:00:00Z"), next)
    }

    @Test
    fun hourlySkipsThousandsOfMissedCycles() {
        val current = Instant.parse("2023-01-01T00:00:00Z")
        val after = Instant.parse("2026-01-01T02:30:00Z")
        val next = nextOccurrence(rule(RepeatUnit.HOURS, interval = 1), berlin, current, after)
        assertEquals(Instant.parse("2026-01-01T03:00:00Z"), next)
    }

    @Test
    fun dailyIntervalGreaterThanOne() {
        val current = local("2026-12-01", "09:00")
        val after = local("2026-12-10", "10:00")
        val next = nextOccurrence(rule(RepeatUnit.DAYS, interval = 3), berlin, current, after)
        assertEquals(local("2026-12-13", "09:00"), next)
    }

    @Test
    fun weeklyWithSeveralWeekdays() {
        val current = local("2026-12-07", "09:00") // Monday
        val after = local("2026-12-07", "10:00")
        val next = nextOccurrence(
            rule(RepeatUnit.WEEKS, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
            berlin,
            current,
            after,
        )
        assertEquals(local("2026-12-09", "09:00"), next)
    }

    @Test
    fun weeklyIntervalSkipsWholeWeeks() {
        val current = local("2026-12-07", "09:00") // Monday
        val after = local("2026-12-14", "10:00")
        val next = nextOccurrence(
            rule(RepeatUnit.WEEKS, interval = 2, weekdays = setOf(DayOfWeek.MONDAY)),
            berlin,
            current,
            after,
        )
        assertEquals(local("2026-12-21", "09:00"), next)
    }

    @Test
    fun weeklySkipsManyMissedCycles() {
        val current = local("2026-01-05", "09:00")
        val after = local("2026-12-01", "10:00")
        val next = nextOccurrence(
            rule(RepeatUnit.WEEKS, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
            berlin,
            current,
            after,
        )
        assertEquals(local("2026-12-04", "09:00"), next)
    }

    @Test
    fun monthlyClampsToMonthEndButKeepsAnchor() {
        val current = local("2026-01-31", "09:00")
        val february = nextOccurrence(rule(RepeatUnit.MONTHS, dayOfMonth = 31), berlin, current, local("2026-02-01", "00:00"))
        assertEquals(local("2026-02-28", "09:00"), february)

        val march = nextOccurrence(rule(RepeatUnit.MONTHS, dayOfMonth = 31), berlin, february!!, local("2026-03-01", "00:00"))
        assertEquals(local("2026-03-31", "09:00"), march)

        val april = nextOccurrence(rule(RepeatUnit.MONTHS, dayOfMonth = 31), berlin, march!!, local("2026-04-01", "00:00"))
        assertEquals(local("2026-04-30", "09:00"), april)

        val may = nextOccurrence(rule(RepeatUnit.MONTHS, dayOfMonth = 31), berlin, april!!, local("2026-05-01", "00:00"))
        assertEquals(local("2026-05-31", "09:00"), may)
    }

    @Test
    fun monthlyIntervalGreaterThanOne() {
        val current = local("2026-11-30", "09:00")
        val next = nextOccurrence(
            rule(RepeatUnit.MONTHS, interval = 2, dayOfMonth = 30),
            berlin,
            current,
            local("2026-12-01", "00:00"),
        )
        assertEquals(local("2027-01-30", "09:00"), next)
    }

    @Test
    fun yearlyLeapDayFallsBackToFebruary28() {
        val current = local("2024-02-29", "09:00")
        val next = nextOccurrence(
            rule(RepeatUnit.YEARS, monthDay = MonthDay(kotlinx.datetime.Month.FEBRUARY, 29)),
            berlin,
            current,
            local("2024-03-01", "00:00"),
        )
        assertEquals(local("2025-02-28", "09:00"), next)
    }

    @Test
    fun yearlyIntervalGreaterThanOne() {
        val current = local("2026-12-14", "09:00")
        val next = nextOccurrence(
            rule(RepeatUnit.YEARS, interval = 2, monthDay = MonthDay(kotlinx.datetime.Month.DECEMBER, 14)),
            berlin,
            current,
            local("2027-01-01", "00:00"),
        )
        assertEquals(local("2028-12-14", "09:00"), next)
    }

    @Test
    fun dstGapShiftsForwardInBerlin() {
        val current = local("2026-03-28", "02:30")
        val next = nextOccurrence(
            rule(RepeatUnit.DAYS, time = LocalTime(2, 30)),
            berlin,
            current,
            local("2026-03-28", "12:00"),
        )
        assertEquals(Instant.parse("2026-03-29T01:30:00Z"), next)
        assertEquals(
            LocalTime(3, 30),
            next!!.toLocalDateTime(berlin).time,
        )
    }

    @Test
    fun dstOverlapChoosesEarlierInstantInBerlin() {
        val current = local("2026-10-24", "02:30")
        val next = nextOccurrence(
            rule(RepeatUnit.DAYS, time = LocalTime(2, 30)),
            berlin,
            current,
            local("2026-10-24", "12:00"),
        )
        assertEquals(Instant.parse("2026-10-25T00:30:00Z"), next)
    }

    @Test
    fun dstGapAndOverlapInNewYork() {
        val spring = nextOccurrence(
            rule(RepeatUnit.DAYS, time = LocalTime(2, 30)),
            newYork,
            local("2026-03-07", "02:30", newYork),
            local("2026-03-07", "12:00", newYork),
        )
        assertEquals(Instant.parse("2026-03-08T07:30:00Z"), spring)

        val autumn = nextOccurrence(
            rule(RepeatUnit.DAYS, time = LocalTime(1, 30)),
            newYork,
            local("2026-10-31", "01:30", newYork),
            local("2026-10-31", "12:00", newYork),
        )
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), autumn)
    }

    @Test
    fun untilIsInclusive() {
        val current = local("2026-12-01", "09:00")
        val onUntil = nextOccurrence(
            rule(RepeatUnit.DAYS, until = LocalDate.parse("2026-12-05")),
            berlin,
            local("2026-12-04", "09:00"),
            local("2026-12-04", "10:00"),
        )
        assertEquals(local("2026-12-05", "09:00"), onUntil)

        val pastUntil = nextOccurrence(
            rule(RepeatUnit.DAYS, until = LocalDate.parse("2026-12-05")),
            berlin,
            local("2026-12-05", "09:00"),
            local("2026-12-05", "10:00"),
        )
        assertNull(pastUntil)

        val beforeStart = nextOccurrence(
            rule(RepeatUnit.DAYS, until = LocalDate.parse("2026-12-05")),
            berlin,
            current,
            local("2026-12-01", "00:00"),
        )
        assertEquals(current, beforeStart)
    }

    @Test
    fun untilEarlierThanCurrentReturnsNull() {
        val current = local("2026-12-10", "09:00")
        val next = nextOccurrence(
            rule(RepeatUnit.DAYS, until = LocalDate.parse("2026-12-05")),
            berlin,
            current,
            local("2026-12-10", "10:00"),
        )
        assertNull(next)
    }

    @Test
    fun monthlyUntilBlocksNextMonth() {
        val current = local("2026-11-30", "09:00")
        val next = nextOccurrence(
            rule(RepeatUnit.MONTHS, dayOfMonth = 30, until = LocalDate.parse("2026-12-29")),
            berlin,
            current,
            local("2026-11-30", "10:00"),
        )
        assertNull(next)
    }
}
