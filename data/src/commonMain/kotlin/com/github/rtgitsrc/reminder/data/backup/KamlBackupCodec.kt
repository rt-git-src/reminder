package com.github.rtgitsrc.reminder.data.backup

import com.charleskorn.kaml.AnchorsAndAliases
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import com.charleskorn.kaml.YamlScalar
import com.github.rtgitsrc.reminder.data.db.toStorage
import com.github.rtgitsrc.reminder.domain.backup.BackupCodec
import com.github.rtgitsrc.reminder.domain.backup.BackupDecodeResult
import com.github.rtgitsrc.reminder.domain.backup.BackupLimits
import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.model.normalized
import com.github.rtgitsrc.reminder.domain.model.normalizedToMillis
import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Parse
import it.krzeminski.snakeyaml.engine.kmp.events.AliasEvent
import it.krzeminski.snakeyaml.engine.kmp.events.CollectionEndEvent
import it.krzeminski.snakeyaml.engine.kmp.events.CollectionStartEvent
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private class FieldParser(val node: YamlNode) {
    fun string(): String? = (node as? YamlScalar)?.content

    private fun scalar(): YamlScalar? = node as? YamlScalar

    fun int(): Int? = scalar()?.content?.trim()?.toIntOrNull()

    fun long(): Long? = scalar()?.content?.trim()?.toLongOrNull()

    fun boolean(): Boolean? = scalar()?.content?.trim()?.lowercase()?.let {
        when (it) {
            "true", "yes" -> true
            "false", "no" -> false
            else -> null
        }
    }

    fun instant(): Instant? = string()?.let { text ->
        runCatching { Instant.parse(text).normalizedToMillis() }.getOrNull()
    }

    fun timeZone(): TimeZone? = string()?.let { runCatching { TimeZone.of(it) }.getOrNull() }

    fun localDate(): LocalDate? = string()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun localTime(): LocalTime? = string()?.let { text ->
        runCatching { LocalTime.parse(text) }.getOrNull()
    }

    fun weekdays(): Set<DayOfWeek>? = (node as? YamlList)?.items?.mapNotNull { item ->
        (item as? YamlScalar)?.content?.let { text ->
            when (text.trim().lowercase()) {
                "mon", "monday" -> DayOfWeek.MONDAY
                "tue", "tuesday" -> DayOfWeek.TUESDAY
                "wed", "wednesday" -> DayOfWeek.WEDNESDAY
                "thu", "thursday" -> DayOfWeek.THURSDAY
                "fri", "friday" -> DayOfWeek.FRIDAY
                "sat", "saturday" -> DayOfWeek.SATURDAY
                "sun", "sunday" -> DayOfWeek.SUNDAY
                else -> null
            }
        }
    }?.toSet()
}

private fun YamlMap.field(name: String): YamlNode? {
    return entries.entries.firstOrNull { [key, _] ->
        key.content.equals(name, ignoreCase = true)
    }?.value?.takeIf { it !is YamlNull }
}

/**
 * Lenient YAML backup codec (SPEC §10). Individual bad fields fall back to
 * defaults; only structurally invalid files fail the whole restore.
 */
class KamlBackupCodec(
    private val defaultLevel: () -> com.github.rtgitsrc.reminder.domain.model.Level,
    private val currentZone: () -> TimeZone,
    private val now: () -> Instant,
    private val ids: IdGenerator,
) : BackupCodec {
    private val yaml = Yaml(
        configuration = YamlConfiguration(
            anchorsAndAliases = AnchorsAndAliases.Forbidden,
            codePointLimit = BackupLimits.MAX_BYTES,
        )
    )

    override fun encode(reminders: List<Reminder>): String {
        BackupLimits.checkCount(reminders.size)
        // Reject huge individual fields before creating escaped copies.
        @Suppress("UnusedVariable")
        for ((id, title, notes) in reminders) {
            BackupLimits.checkBytes(title.length)
            BackupLimits.checkBytes(notes.length)
        }
        if (reminders.isEmpty()) return "reminders: []\n"
        val builder = StringBuilder()
        builder.append("reminders:\n")
        for ((id, title, notes, scheduledAt, timeZone, snoozedUntil, level, repeat, finished, finishedAt, updatedAt) in reminders) {
            builder.append("  - id: \"").append(id).append("\"\n")
            builder.append("    title: \"").append(escape(title)).append("\"\n")
            builder.append("    notes: \"").append(escape(notes)).append("\"\n")
            builder.append("    scheduledAt: \"").append(offsetFormat(scheduledAt, timeZone)).append("\"\n")
            builder.append("    timeZone: \"").append(timeZone.id).append("\"\n")
            builder.append("    snoozedUntil: ").append(snoozedUntil?.let { "\"${offsetFormat(it, timeZone)}\"" } ?: "null")
                .append("\n")
            builder.append("    level: ").append(level.toStorage()).append("\n")
            if (repeat == null) {
                builder.append("    repeat: null\n")
            } else {
                builder.append("    repeat:\n")
                builder.append("      unit: ").append(repeat.unit.name.lowercase()).append("\n")
                builder.append("      interval: ").append(repeat.interval).append("\n")
                builder.append("      localTime: \"").append(repeat.localTime.format()).append("\"\n")
                builder.append("      weekdays: ")
                if (repeat.weekdays.isEmpty()) {
                    builder.append("null")
                } else {
                    builder.append("[")
                    builder.append(
                        repeat.weekdays.sortedBy { it.isoDayNumber }
                            .joinToString(", ") { it.name.slice(0..2).lowercase() },
                    )
                    builder.append("]")
                }
                builder.append("\n")
                builder.append("      dayOfMonth: ").append(repeat.dayOfMonth ?: "null").append("\n")
                builder.append("      month: ").append(repeat.monthDay?.month?.number ?: "null").append("\n")
                builder.append("      day: ").append(repeat.monthDay?.day ?: "null").append("\n")
                builder.append("      until: ").append(repeat.until?.let { "\"$it\"" } ?: "null").append("\n")
            }
            builder.append("    finished: ").append(finished).append("\n")
            builder.append("    finishedAt: ").append(finishedAt?.let { "\"${offsetFormat(it, timeZone)}\"" } ?: "null")
                .append("\n")
            builder.append("    updatedAt: \"").append(offsetFormat(updatedAt, timeZone)).append("\"\n")
            BackupLimits.checkBytes(builder.length)
        }
        return builder.toString().also { BackupLimits.checkBytes(it.encodeToByteArray().size) }
    }

    override fun decode(text: String): BackupDecodeResult {
        if (text.length > BackupLimits.MAX_BYTES || text.encodeToByteArray().size > BackupLimits.MAX_BYTES) {
            return BackupDecodeResult.Invalid("backup too large", limitExceeded = true)
        }
        val root: YamlNode = try {
            // Kaml has no depth option. Its underlying event parser is iterative;
            // bound structure before Kaml recursively builds the in-memory tree.
            var depth = 0
            var events = 0
            for (event in Parse(LoadSettings(codePointLimit = BackupLimits.MAX_BYTES)).parse(text)) {
                require(++events <= 500_000) { "YAML structure too large" }
                when (event) {
                    is AliasEvent -> error("YAML aliases are forbidden")
                    is CollectionStartEvent -> require(++depth <= 32) { "YAML nesting too deep" }
                    is CollectionEndEvent -> depth--
                    else -> Unit
                }
            }
            yaml.parseToYamlNode(text)
        } catch (e: Exception) {
            return BackupDecodeResult.Invalid("not valid YAML")
        }

        val entries: List<YamlNode> = when (root) {
            is YamlMap -> (root.field("reminders") as? YamlList)?.items
            is YamlList -> root.items
            else -> null
        } ?: return BackupDecodeResult.Invalid("unsupported root shape")
        if (entries.size > BackupLimits.MAX_REMINDERS) {
            return BackupDecodeResult.Invalid("too many reminders", limitExceeded = true)
        }

        val nowInstant = now()
        val zone = currentZone()
        val default = defaultLevel()

        val byId = LinkedHashMap<String, Reminder>()
        for (entry in entries) {
            val map = entry as? YamlMap ?: continue
            val reminder = decodeReminder(map, nowInstant, zone, default)
            val existing = byId[reminder.id]
            // Duplicate IDs keep the newest updatedAt; a tie keeps the first entry.
            if (existing == null || reminder.updatedAt > existing.updatedAt) {
                byId[reminder.id] = reminder
            }
        }
        return BackupDecodeResult.Success(byId.values.toList())
    }

    private fun decodeReminder(
        map: YamlMap,
        nowInstant: Instant,
        deviceZone: TimeZone,
        default: com.github.rtgitsrc.reminder.domain.model.Level,
    ): Reminder {
        val scheduledAt = map.field("scheduledAt")?.let { FieldParser(it).instant() } ?: nowInstant
        val zone = map.field("timeZone")?.let { FieldParser(it).timeZone() } ?: deviceZone
        val finished = map.field("finished")?.let { FieldParser(it).boolean() } ?: false
        val updatedAt = map.field("updatedAt")?.let { FieldParser(it).instant() }
            ?: Instant.DISTANT_PAST
        val finishedAt = map.field("finishedAt")?.let { FieldParser(it).instant() }
            ?: if (finished) updatedAt.takeIf { it != Instant.DISTANT_PAST } ?: nowInstant else null
        val snoozedUntil = map.field("snoozedUntil")?.let { FieldParser(it).instant() }

        val repeat: RepeatRule? = when (val repeatMap = map.field("repeat")) {
            null, is YamlNull -> null
            is YamlMap -> decodeRepeat(repeatMap, scheduledAt, zone)
            else -> null
        }

        // SPEC §10.3 normalization.
        val clearSnooze = repeat != null || finished
        val clearFinishedAt = !finished

        return Reminder(
            id = map.field("id")?.let { FieldParser(it).string() }
                ?.takeIf { it.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) }
                ?: ids.newId(),
            title = map.field("title")?.let { FieldParser(it).string() } ?: "",
            notes = map.field("notes")?.let { FieldParser(it).string() } ?: "",
            scheduledAt = scheduledAt,
            timeZone = zone,
            snoozedUntil = if (clearSnooze) null else snoozedUntil,
            level = decodeLevel(map.field("level")?.let { FieldParser(it).string() }, default),
            repeat = repeat,
            finished = finished,
            finishedAt = if (clearFinishedAt) null else finishedAt,
            updatedAt = updatedAt,
            revision = "", // Assigned by the repository when the import is accepted.
        ).normalized()
    }

    private fun decodeLevel(text: String?, fallback: com.github.rtgitsrc.reminder.domain.model.Level) =
        when (text?.trim()?.lowercase()) {
            "normal" -> com.github.rtgitsrc.reminder.domain.model.Level.NORMAL
            "important" -> com.github.rtgitsrc.reminder.domain.model.Level.IMPORTANT
            "urgent" -> com.github.rtgitsrc.reminder.domain.model.Level.URGENT
            else -> fallback
        }

    private fun decodeRepeat(
        map: YamlMap,
        scheduledAt: Instant,
        zone: TimeZone,
    ): RepeatRule? {
        val unit = map.field("unit")?.let { FieldParser(it).string() }
            ?.let { text -> runCatching { RepeatUnit.valueOf(text.trim().uppercase()) }.getOrNull() }
            ?: return null

        val scheduledLocal = scheduledAt.toLocalDateTime(zone)
        val interval = map.field("interval")?.let { FieldParser(it).int() }?.takeIf { it >= 1 } ?: 1
        val localTime = map.field("localTime")?.let { FieldParser(it).localTime() }
            ?: scheduledLocal.time

        val weekdays = if (unit == RepeatUnit.WEEKS) {
            map.field("weekdays")?.let { FieldParser(it).weekdays() }
                ?.takeIf { it.isNotEmpty() }
                ?: setOf(scheduledLocal.date.dayOfWeek)
        } else {
            emptySet()
        }

        val dayOfMonth = if (unit == RepeatUnit.MONTHS) {
            when (val parsed = map.field("dayOfMonth")?.let { FieldParser(it).int() }) {
                null -> scheduledLocal.date.day
                in 1..31 -> parsed
                else -> scheduledLocal.date.day
            }
        } else {
            null
        }

        val monthDay = if (unit == RepeatUnit.YEARS) {
            val monthNode = map.field("month")?.let { FieldParser(it).int() }
            val dayNode = map.field("day")?.let { FieldParser(it).int() }
            val month = monthNode?.takeIf { it in 1..12 } ?: scheduledLocal.date.month.number
            val day = dayNode?.takeIf { it in 1..31 } ?: scheduledLocal.date.day
            // Impossible dates fall back to the scheduled date's components.
            if (month != scheduledLocal.date.month.number || day != scheduledLocal.date.day) {
                val valid = runCatching { LocalDate(month = Month(month), day = day, year = 2024) }.isSuccess
                if (valid) MonthDay(Month(month), day) else MonthDay(scheduledLocal.date.month, scheduledLocal.date.day)
            } else {
                MonthDay(scheduledLocal.date.month, scheduledLocal.date.day)
            }
        } else {
            null
        }

        val until = map.field("until")?.let { FieldParser(it).localDate() }

        return RepeatRule(
            unit = unit,
            interval = interval,
            localTime = LocalTime(localTime.hour, localTime.minute),
            weekdays = weekdays,
            dayOfMonth = dayOfMonth,
            monthDay = monthDay,
            until = until,
        )
    }

    private fun escape(text: String): String =
        kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.serializer<String>(), text)
            .drop(1).dropLast(1)

    /** ISO-8601 with offset in the reminder's stored zone. */
    private fun offsetFormat(instant: Instant, zone: TimeZone): String {
        val local = instant.toLocalDateTime(zone)
        val offset = zone.offsetAt(instant)
        return buildString {
            append(local.date)
            append('T')
            append(local.time.hour.toString().padStart(2, '0'))
            append(':')
            append(local.time.minute.toString().padStart(2, '0'))
            append(':')
            append(local.time.second.toString().padStart(2, '0'))
            val millis = instant.nanosecondsOfSecond / 1_000_000
            if (millis != 0) append('.').append(millis.toString().padStart(3, '0'))
            append(offset.toString())
        }
    }

    private fun LocalTime.format(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
}
