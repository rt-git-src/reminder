package com.github.rtgitsrc.reminder.domain

import com.github.rtgitsrc.reminder.domain.list.GroupLabel
import com.github.rtgitsrc.reminder.domain.list.groupReminders
import com.github.rtgitsrc.reminder.domain.list.nextListBoundary
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class GroupingTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(dateTime: String): Instant =
        LocalDateTime.parse(dateTime).toInstant(zone)

    private fun reminder(
        id: String,
        scheduledAt: Instant,
        title: String = id,
        finished: Boolean = false,
        finishedAt: Instant? = null,
        updatedAt: Instant = scheduledAt,
    ) = Reminder(
        id = id,
        title = title,
        notes = "",
        scheduledAt = scheduledAt,
        timeZone = zone,
        snoozedUntil = null,
        level = Level.NORMAL,
        repeat = null,
        finished = finished,
        finishedAt = finishedAt,
        updatedAt = updatedAt,
        revision = "rev-$id",
    )

    private val now = at("2026-12-03T12:00")

    @Test
    fun everyDayBoundaryAndExactNow() {
        val dates = listOf(
            "2026-12-03T12:00", "2026-12-03T12:01", "2026-12-04T09:00",
            "2026-12-05T09:00", "2026-12-09T09:00", "2026-12-10T09:00", "2027-01-01T09:00"
        )
        val groups = groupReminders(dates.mapIndexed { i, date -> reminder("$i", at(date)) }, now, zone)
        assertEquals(
            listOf(
                GroupLabel.Pending, GroupLabel.Today, GroupLabel.Tomorrow,
                GroupLabel.Weekday(kotlinx.datetime.DayOfWeek.SATURDAY),
                GroupLabel.Weekday(kotlinx.datetime.DayOfWeek.WEDNESDAY),
                GroupLabel.Date(LocalDate.parse("2026-12-10"), false),
                GroupLabel.Date(LocalDate.parse("2027-01-01"), true),
            ),
            groups.map { it.label },
        )
        assertEquals(listOf("0"), groups.first().reminders.map { it.id })
    }

    @Test
    fun simultaneousUpcomingBreaksTiesByTitleThenId() {
        val time = at("2026-12-03T18:00")
        val groups = groupReminders(
            listOf(
                reminder("z", time, "B"),
                reminder("b", time, "A"),
                reminder("a", time, "A"),
            ),
            now,
            zone,
        )
        assertEquals(listOf("a", "b", "z"), groups.single().reminders.map { it.id })
    }

    @Test
    fun groupsInSpecifiedOrder() {
        val reminders = listOf(
            reminder("upcoming-week", at("2026-12-14T09:00")),
            reminder("finished-old", at("2026-12-01T09:00"), finished = true, finishedAt = at("2026-12-01T10:00")),
            reminder("pending-old", at("2026-12-02T08:00")),
            reminder("tomorrow", at("2026-12-04T09:00")),
            reminder("today", at("2026-12-03T18:00")),
            reminder("finished-new", at("2026-12-02T09:00"), finished = true, finishedAt = at("2026-12-03T11:00")),
            reminder("weekday", at("2026-12-08T09:00")),
        )
        val groups = groupReminders(reminders, now, zone)
        val labels = groups.map { it.label }
        assertEquals(
            listOf(
                GroupLabel.Pending,
                GroupLabel.Today,
                GroupLabel.Tomorrow,
                GroupLabel.Weekday(LocalDate.parse("2026-12-08").dayOfWeek),
                GroupLabel.Date(LocalDate.parse("2026-12-14"), false),
                GroupLabel.Finished,
            ),
            labels,
        )
    }

    @Test
    fun pendingSortedOldestFirst() {
        val groups = groupReminders(
            listOf(
                reminder("b", at("2026-12-03T08:00")),
                reminder("a", at("2026-12-01T08:00")),
            ),
            now,
            zone,
        )
        assertEquals(1, groups.size)
        assertEquals(listOf("a", "b"), groups[0].reminders.map { it.id })
    }

    @Test
    fun finishedSortedByFinishedAtDescending() {
        val groups = groupReminders(
            listOf(
                reminder("old", at("2026-12-01T09:00"), finished = true, finishedAt = at("2026-12-01T10:00")),
                reminder("new", at("2026-11-30T09:00"), finished = true, finishedAt = at("2026-12-03T09:00")),
            ),
            now,
            zone,
        )
        val finished = groups.single { it.label == GroupLabel.Finished }
        assertEquals(listOf("new", "old"), finished.reminders.map { it.id })
    }

    @Test
    fun emptyGroupsAreNotShown() {
        val groups = groupReminders(listOf(reminder("today", at("2026-12-03T13:00"))), now, zone)
        assertEquals(listOf<GroupLabel>(GroupLabel.Today), groups.map { it.label })
    }

    @Test
    fun emptyListGivesNoGroups() {
        assertEquals(0, groupReminders(emptyList(), now, zone).size)
    }

    @Test
    fun dateLabelAddsYearWhenDifferent() {
        val groups = groupReminders(
            listOf(reminder("far", at("2027-12-14T09:00"))),
            now,
            zone,
        )
        val label = groups[0].label as GroupLabel.Date
        kotlin.test.assertTrue(label.showYear)
    }

    @Test
    fun boundaryIsNextUpcomingOrMidnight() {
        val reminders = listOf(
            reminder("a", at("2026-12-03T18:00")),
            reminder("b", at("2026-12-04T09:00")),
        )
        assertEquals(at("2026-12-03T18:00"), nextListBoundary(reminders, now, zone))
        assertEquals(at("2026-12-04T00:00"), nextListBoundary(emptyList(), now, zone))
        assertEquals(
            at("2026-12-04T00:00"),
            nextListBoundary(
                listOf(reminder("past", at("2026-12-02T08:00"))),
                now,
                zone,
            ),
        )
    }

    @Test
    fun boundaryIsMidnightWhenOnlyFinishedRemain() {
        val reminders = listOf(
            reminder("f", at("2026-12-02T09:00"), finished = true, finishedAt = at("2026-12-02T10:00")),
        )
        assertEquals(at("2026-12-04T00:00"), nextListBoundary(reminders, now, zone))
    }
}
