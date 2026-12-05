package com.github.rtgitsrc.reminder.data

import com.github.rtgitsrc.reminder.data.backup.KamlBackupCodec
import com.github.rtgitsrc.reminder.domain.backup.BackupDecodeResult
import com.github.rtgitsrc.reminder.domain.backup.BackupLimitExceeded
import com.github.rtgitsrc.reminder.domain.backup.BackupLimits
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class BackupCodecTest {

    @Test
    fun excessiveBytesAndRecordCountsAreRejectedBeforeRestore() {
        assertTrue(assertIs<BackupDecodeResult.Invalid>(codec().decode("x".repeat(BackupLimits.MAX_BYTES + 1))).limitExceeded)
        assertTrue(assertIs<BackupDecodeResult.Invalid>(codec().decode("reminders:\n" + "  - {}\n".repeat(10_001))).limitExceeded)
        assertFailsWith<BackupLimitExceeded> { codec().encode(List(10_001) { reminder() }) }
        assertFailsWith<BackupLimitExceeded> { codec().encode(listOf(reminder(notes = "é".repeat(BackupLimits.MAX_BYTES / 2)))) }
    }

    @Test
    fun aliasesAndDeepFlowOrBlockStructuresFailPredictably() {
        assertIs<BackupDecodeResult.Invalid>(codec().decode("reminders: [&item {}, *item]"))
        assertIs<BackupDecodeResult.Invalid>(codec().decode("[".repeat(2_000) + "0" + "]".repeat(2_000)))
        val block = (0..100).joinToString("\n") { "  ".repeat(it) + "nested:" }
        assertIs<BackupDecodeResult.Invalid>(codec().decode(block))
    }

    @Test
    fun successfulLargeUnicodeExportCanBeImported() {
        val original = reminder(notes = "é🙂\n".repeat(20_000))
        assertEquals(portable(original), portable(decodeSingle(codec().encode(listOf(original)))))
    }

    @Test
    fun maximumRecordCountWithFullRepeatRulesRemainsImportable() {
        val repeat = RepeatRule(RepeatUnit.WEEKS, 2, LocalTime(9, 0), DayOfWeek.entries.toSet())
        val reminders = List(BackupLimits.MAX_REMINDERS) { index ->
            reminder(id = "00000000-0000-0000-0000-${index.toString().padStart(12, '0')}", repeat = repeat)
        }
        val exported = codec().encode(reminders)
        val imported = assertIs<BackupDecodeResult.Success>(codec().decode(exported))
        assertEquals(reminders.size, imported.reminders.size)
    }

    @Test
    fun emptyBackupIsAValidEmptyRestore() {
        val result = codec().decode(codec().encode(emptyList()))
        assertTrue(result is BackupDecodeResult.Success)
        assertTrue(result.reminders.isEmpty())
    }

    @Test
    fun portablePrecisionAndControlCharactersRoundTrip() {
        val original = reminder(
            notes = "First\r\nSecond\t\\\"quoted\"",
            scheduledAt = Instant.parse("2026-12-01T08:00:00.123Z"),
            updatedAt = Instant.parse("2026-12-01T08:00:00.987Z"),
        )
        assertEquals(portable(original), portable(decodeSingle(codec().encode(listOf(original)))))
    }

    private val zone = TimeZone.of("Europe/Berlin")
    private val now = Instant.parse("2026-12-03T10:00:00Z")
    private val ids = TestIds()

    private fun codec() = KamlBackupCodec(
        defaultLevel = { Level.IMPORTANT },
        currentZone = { zone },
        now = { now },
        ids = ids,
    )

    private fun reminder(
        id: String = "6f1c2a4e-2b9e-4a35-9a43-0e4b0c7f2d11",
        title: String = "Dentist",
        notes: String = "Bring the card",
        scheduledAt: Instant = Instant.parse("2026-12-01T08:00:00Z"),
        snoozedUntil: Instant? = null,
        level: Level = Level.IMPORTANT,
        repeat: RepeatRule? = null,
        finished: Boolean = false,
        finishedAt: Instant? = null,
        updatedAt: Instant = Instant.parse("2026-11-29T17:22:05Z"),
        revision: String = "rev-a",
    ) = Reminder(
        id, title, notes, scheduledAt, zone, snoozedUntil, level, repeat,
        finished, finishedAt, updatedAt, revision,
    )

    private fun portable(r: Reminder) = listOf(
        r.id, r.title, r.notes, r.scheduledAt, r.timeZone, r.snoozedUntil, r.level,
        r.repeat, r.finished, r.finishedAt, r.updatedAt,
    )

    private fun decodeSingle(text: String): Reminder {
        val result = codec().decode(text)
        assertTrue(result is BackupDecodeResult.Success, "expected success, got $result")
        return result.reminders.single()
    }

    @Test
    fun roundTripPreservesPortableFields() {
        val original = reminder(
            snoozedUntil = Instant.parse("2026-12-01T09:00:00Z"),
            title = "Say \"hi\" & \\ leave",
            notes = "line one\nline two",
        )
        val text = codec().encode(listOf(original))
        val decoded = decodeSingle(text)
        assertEquals(portable(original.copy(revision = decoded.revision)), portable(decoded))
        assertTrue(decoded.revision != "rev-a")
    }

    @Test
    fun roundTripPreservesRepeatRule() {
        val original = reminder(
            repeat = RepeatRule(
                RepeatUnit.WEEKS,
                interval = 2,
                localTime = LocalTime(9, 0),
                weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
                until = LocalDate.parse("2027-01-31"),
            ),
        )
        val decoded = decodeSingle(codec().encode(listOf(original)))
        assertEquals(original.repeat, decoded.repeat)
        assertEquals(original.scheduledAt, decoded.scheduledAt)
    }

    @Test
    fun roundTripPreservesYearlyAnchor() {
        val original = reminder(
            repeat = RepeatRule(
                RepeatUnit.YEARS,
                localTime = LocalTime(7, 30),
                monthDay = MonthDay(Month.FEBRUARY, 29),
            ),
        )
        val decoded = decodeSingle(codec().encode(listOf(original)))
        assertEquals(MonthDay(Month.FEBRUARY, 29), decoded.repeat?.monthDay)
    }

    @Test
    fun encodeUsesOffsetAndStableFileNameFields() {
        val text = codec().encode(listOf(reminder()))
        assertTrue(text.contains("scheduledAt: \"2026-12-01T09:00:00+01:00\""), text)
        assertTrue(text.contains("timeZone: \"Europe/Berlin\""), text)
        assertTrue(text.contains("level: important"), text)
        assertTrue(!text.contains("revision"), text)
    }

    @Test
    fun invalidYamlIsRejected() {
        assertTrue(codec().decode("::: not yaml :::") is BackupDecodeResult.Invalid)
    }

    @Test
    fun wrongRootIsRejected() {
        assertTrue(codec().decode("hello") is BackupDecodeResult.Invalid)
        assertTrue(codec().decode("foo:\n  bar: 1\n") is BackupDecodeResult.Invalid)
    }

    @Test
    fun bareListRootIsAccepted() {
        val text = """
            - id: "a"
              title: "Bare"
        """.trimIndent()
        val result = codec().decode(text)
        assertTrue(result is BackupDecodeResult.Success)
        assertEquals("Bare", result.reminders.single().title)
    }

    @Test
    fun nonMapEntriesAreSkippedSilently() {
        val text = """
            reminders:
              - "just a string"
              - 42
              - id: "ok"
                title: "Kept"
        """.trimIndent()
        val result = codec().decode(text)
        assertTrue(result is BackupDecodeResult.Success)
        assertEquals(1, result.reminders.size)
        assertEquals("Kept", result.reminders.single().title)
    }

    @Test
    fun unknownKeysAreIgnored() {
        val text = """
            reminders:
              - id: "a"
                title: "X"
                whatever: 1
                nested:
                  deep: true
        """.trimIndent()
        assertEquals("X", decodeSingle(text).title)
    }

    @Test
    fun missingIdGetsNewUuid() {
        val decoded = decodeSingle("reminders:\n  - title: \"No id\"\n")
        assertTrue(decoded.id.isNotBlank())
        assertTrue(decoded.id != "No id")
    }

    @Test
    fun badScheduledAtFallsBackToRestoreMoment() {
        val decoded = decodeSingle("reminders:\n  - id: a\n    scheduledAt: \"nonsense\"\n")
        assertEquals(now, decoded.scheduledAt)
    }

    @Test
    fun badTimeZoneFallsBackToDeviceZone() {
        val decoded = decodeSingle("reminders:\n  - id: a\n    timeZone: \"Mars/Olympus\"\n")
        assertEquals(zone, decoded.timeZone)
    }

    @Test
    fun badLevelFallsBackToSettingsDefault() {
        val decoded = decodeSingle("reminders:\n  - id: a\n    level: screaming\n")
        assertEquals(Level.IMPORTANT, decoded.level)
    }

    @Test
    fun missingTitleAndNotesBecomeEmpty() {
        val decoded = decodeSingle("reminders:\n  - id: a\n")
        assertEquals("", decoded.title)
        assertEquals("", decoded.notes)
    }

    @Test
    fun finishedWithoutFinishedAtUsesUpdatedAt() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                finished: true
                updatedAt: "2026-11-01T10:00:00Z"
            """.trimIndent(),
        )
        assertTrue(decoded.finished)
        assertEquals(Instant.parse("2026-11-01T10:00:00Z"), decoded.finishedAt)
    }

    @Test
    fun finishedWithoutFinishedAtOrUpdatedAtUsesRestoreMoment() {
        val decoded = decodeSingle("reminders:\n  - id: a\n    finished: true\n")
        assertEquals(now, decoded.finishedAt)
    }

    @Test
    fun missingUpdatedAtIsDistantPast() {
        val decoded = decodeSingle("reminders:\n  - id: a\n")
        assertEquals(Instant.fromEpochMilliseconds(Instant.DISTANT_PAST.toEpochMilliseconds()), decoded.updatedAt)
    }

    @Test
    fun invalidRepeatBecomesOneOff() {
        assertNull(decodeSingle("reminders:\n  - id: a\n    repeat: \"weekly\"\n").repeat)
        assertNull(decodeSingle("reminders:\n  - id: a\n    repeat:\n      unit: fortnightly\n").repeat)
        assertNull(decodeSingle("reminders:\n  - id: a\n    repeat: null\n").repeat)
    }

    @Test
    fun repeatFieldFallbacks() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                scheduledAt: "2026-12-01T09:30:00Z"
                repeat:
                  unit: weeks
                  interval: 0
                  weekdays: []
                  until: "not-a-date"
            """.trimIndent(),
        )
        val rule = decoded.repeat!!
        assertEquals(1, rule.interval)
        assertEquals(setOf(decoded.scheduledAt.toLocalTimeDay(zone)), rule.weekdays)
        assertNull(rule.until)
        assertEquals(LocalTime(10, 30), rule.localTime)
    }

    @Test
    fun monthlyDayFallbackToScheduledDay() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                scheduledAt: "2026-12-14T09:00:00Z"
                repeat:
                  unit: months
                  dayOfMonth: 99
            """.trimIndent(),
        )
        assertEquals(14, decoded.repeat!!.dayOfMonth)
    }

    @Test
    fun impossibleYearlyDateFallsBackToScheduledDate() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                scheduledAt: "2026-12-14T09:00:00Z"
                repeat:
                  unit: years
                  month: 2
                  day: 30
            """.trimIndent(),
        )
        assertEquals(MonthDay(Month.DECEMBER, 14), decoded.repeat!!.monthDay)
    }

    @Test
    fun leapDayYearlyRuleIsValid() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                scheduledAt: "2024-02-29T09:00:00Z"
                repeat:
                  unit: years
                  month: 2
                  day: 29
            """.trimIndent(),
        )
        assertEquals(MonthDay(Month.FEBRUARY, 29), decoded.repeat!!.monthDay)
    }

    @Test
    fun snoozeIsClearedOnRepeatingAndFinished() {
        val repeating = decodeSingle(
            """
            reminders:
              - id: a
                snoozedUntil: "2026-12-01T10:00:00Z"
                repeat:
                  unit: days
            """.trimIndent(),
        )
        assertNull(repeating.snoozedUntil)

        val finished = decodeSingle(
            """
            reminders:
              - id: a
                snoozedUntil: "2026-12-01T10:00:00Z"
                finished: true
            """.trimIndent(),
        )
        assertNull(finished.snoozedUntil)
    }

    @Test
    fun finishedAtIsClearedOnUnfinished() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                finished: false
                finishedAt: "2026-12-01T10:00:00Z"
            """.trimIndent(),
        )
        assertNull(decoded.finishedAt)
    }

    @Test
    fun precisionIsNormalizedToMillisAndMinutes() {
        val decoded = decodeSingle(
            """
            reminders:
              - id: a
                scheduledAt: "2026-12-01T09:30:00.123456789Z"
                repeat:
                  unit: days
                  localTime: "09:30:59"
            """.trimIndent(),
        )
        assertEquals(0, decoded.scheduledAt.toEpochMilliseconds() % 1_000 - 123)
        assertEquals(LocalTime(9, 30), decoded.repeat!!.localTime)
    }

    @Test
    fun duplicateImportedIdsKeepNewestAndCountOnce() {
        val codec = codec()
        val text = """
            reminders:
              - id: "6f1c2a4e-2b9e-4a35-9a43-0e4b0c7f2d11"
                title: "Newer"
                updatedAt: "2026-12-05T10:00:00Z"
              - id: "6f1c2a4e-2b9e-4a35-9a43-0e4b0c7f2d11"
                title: "Older"
                updatedAt: "2026-12-01T10:00:00Z"
        """.trimIndent()
        val result = codec.decode(text) as BackupDecodeResult.Success
        assertEquals(1, result.reminders.size)
        assertEquals("Newer", result.reminders.single().title)
    }

    @Test
    fun duplicateTieKeepsFirstEntry() {
        val text = """
            reminders:
              - id: "6f1c2a4e-2b9e-4a35-9a43-0e4b0c7f2d11"
                title: "First"
                updatedAt: "2026-12-05T10:00:00Z"
              - id: "6f1c2a4e-2b9e-4a35-9a43-0e4b0c7f2d11"
                title: "Second"
                updatedAt: "2026-12-05T10:00:00Z"
        """.trimIndent()
        val decoded = (codec().decode(text) as BackupDecodeResult.Success).reminders
        assertEquals("First", decoded.first().title)
    }
}

private fun Instant.toLocalTimeDay(zone: TimeZone) =
    this.toLocalDateTime(zone).date.dayOfWeek
