package com.github.rtgitsrc.reminder.domain.schedule

import com.github.rtgitsrc.reminder.domain.model.Level

enum class PlatformKind { ANDROID, IOS }

/** A snapshot of the alert capabilities the platform currently grants. */
data class AlertCapabilities(
    val platform: PlatformKind,
    val notificationsAllowed: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val fullScreenAllowed: Boolean = true,
    val alarmKitAvailable: Boolean = false,
    val alarmKitAuthorized: Boolean = false,
    val timeSensitiveAllowed: Boolean = true,
)

enum class ScheduleMechanism {
    INEXACT_ALARM,
    EXACT_ALARM,
    ALARM_CLOCK,
    NOTIFICATION,
    ALARM_KIT,
    NONE,
}

enum class DowngradeReason {
    EXACT_ALARM_NOT_ALLOWED,
    FULL_SCREEN_NOT_ALLOWED,
    ALARM_KIT_UNAVAILABLE,
    ALARM_KIT_NOT_AUTHORIZED,
    TIME_SENSITIVE_DISABLED,
    NOTIFICATIONS_DISABLED,
    NOTIFICATION_WINDOW_EXHAUSTED,
    SCHEDULING_FAILED,
}

sealed interface SchedulingResult {
    data class Scheduled(val level: Level, val mechanism: ScheduleMechanism) : SchedulingResult
    data class Fallback(
        val level: Level,
        val mechanism: ScheduleMechanism,
        val reason: DowngradeReason,
    ) : SchedulingResult

    data class Unscheduled(val reason: DowngradeReason) : SchedulingResult

    val scheduledLevel: Level?
        get() = when (this) {
            is Scheduled -> level
            is Fallback -> level
            is Unscheduled -> null
        }

    val isWarning: Boolean
        get() = this is Fallback || this is Unscheduled
}

data class ReminderScheduleOutcome(
    val reminderId: String,
    val revision: String,
    val result: SchedulingResult,
)

data class ReconciliationResult(
    val capabilities: AlertCapabilities,
    val outcomes: List<ReminderScheduleOutcome>,
) {
    fun outcomeFor(id: String): ReminderScheduleOutcome? = outcomes.firstOrNull { it.reminderId == id }

    companion object {
        fun empty(capabilities: AlertCapabilities = AlertCapabilities(PlatformKind.ANDROID)) =
            ReconciliationResult(capabilities, emptyList())
    }
}

interface ReminderScheduler {
    /** Rebuilds platform registrations from current committed state. */
    suspend fun reconcile(): ReconciliationResult
}

/**
 * Pure capability-based level decision (SPEC §9.4). Stored level is never
 * changed by this function.
 */
fun capabilityLevel(requested: Level, caps: AlertCapabilities): Level = when (caps.platform) {
    PlatformKind.ANDROID -> when {
        requested == Level.NORMAL -> Level.NORMAL
        !caps.exactAlarmsAllowed -> Level.NORMAL
        else -> requested
    }

    PlatformKind.IOS -> {
        if (requested == Level.URGENT && caps.alarmKitAvailable && caps.alarmKitAuthorized) {
            Level.URGENT
        } else if (requested == Level.NORMAL) {
            Level.NORMAL
        } else if (caps.timeSensitiveAllowed) {
            Level.IMPORTANT
        } else {
            Level.NORMAL
        }
    }
}

/** Human-readable explanation key for a downgrade, resolved to strings by the UI. */
fun capabilityDowngradeReason(requested: Level, caps: AlertCapabilities): DowngradeReason? {
    if (capabilityLevel(requested, caps) == requested) return null
    return when (caps.platform) {
        PlatformKind.ANDROID -> DowngradeReason.EXACT_ALARM_NOT_ALLOWED
        PlatformKind.IOS -> when {
            requested == Level.URGENT && !caps.alarmKitAvailable -> DowngradeReason.ALARM_KIT_UNAVAILABLE
            requested == Level.URGENT && !caps.alarmKitAuthorized -> DowngradeReason.ALARM_KIT_NOT_AUTHORIZED
            else -> DowngradeReason.TIME_SENSITIVE_DISABLED
        }
    }
}
