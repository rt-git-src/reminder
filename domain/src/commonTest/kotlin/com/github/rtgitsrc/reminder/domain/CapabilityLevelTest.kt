package com.github.rtgitsrc.reminder.domain

import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.PlatformKind
import com.github.rtgitsrc.reminder.domain.schedule.capabilityDowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.capabilityLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CapabilityLevelTest {

    @Test
    fun exhaustiveCapabilitiesAreIndependentOfNotificationPermissionAndFullScreen() {
        val booleans = listOf(false, true)
        for (notifications in booleans) for (exact in booleans) for (fullScreen in booleans)
            for (available in booleans) for (authorized in booleans) for (timeSensitive in booleans) {
                for (level in Level.entries) {
                    val android = caps(
                        platform = PlatformKind.ANDROID,
                        notifications = notifications,
                        exact = exact,
                        fullScreen = fullScreen,
                        alarmKitAvailable = available,
                        alarmKitAuthorized = authorized,
                        timeSensitive = timeSensitive,
                    )
                    assertEquals(if (exact) level else Level.NORMAL, capabilityLevel(level, android))
                    val ios = android.copy(platform = PlatformKind.IOS)
                    val expected = when {
                        level == Level.NORMAL -> Level.NORMAL
                        level == Level.URGENT && available && authorized -> Level.URGENT
                        timeSensitive -> Level.IMPORTANT
                        else -> Level.NORMAL
                    }
                    assertEquals(expected, capabilityLevel(level, ios))
                }
            }
    }

    private fun caps(
        platform: PlatformKind,
        notifications: Boolean = true,
        exact: Boolean = true,
        fullScreen: Boolean = true,
        alarmKitAvailable: Boolean = false,
        alarmKitAuthorized: Boolean = false,
        timeSensitive: Boolean = true,
    ) = AlertCapabilities(
        platform = platform,
        notificationsAllowed = notifications,
        exactAlarmsAllowed = exact,
        fullScreenAllowed = fullScreen,
        alarmKitAvailable = alarmKitAvailable,
        alarmKitAuthorized = alarmKitAuthorized,
        timeSensitiveAllowed = timeSensitive,
    )

    @Test
    fun androidNormalStaysNormal() {
        assertEquals(
            Level.NORMAL,
            capabilityLevel(Level.NORMAL, caps(PlatformKind.ANDROID, exact = false)),
        )
    }

    @Test
    fun androidWithoutExactDowngradesToNormal() {
        for (requested in listOf(Level.IMPORTANT, Level.URGENT)) {
            assertEquals(Level.NORMAL, capabilityLevel(requested, caps(PlatformKind.ANDROID, exact = false)))
        }
    }

    @Test
    fun androidWithExactKeepsLevel() {
        for (requested in Level.entries) {
            assertEquals(
                requested,
                capabilityLevel(requested, caps(PlatformKind.ANDROID, exact = true, fullScreen = false)),
            )
        }
    }

    @Test
    fun androidUrgentWithoutFullScreenIsNotDowngraded() {
        assertEquals(Level.URGENT, capabilityLevel(Level.URGENT, caps(PlatformKind.ANDROID, fullScreen = false)))
        assertNull(capabilityDowngradeReason(Level.URGENT, caps(PlatformKind.ANDROID, fullScreen = false)))
    }

    @Test
    fun androidDowngradeReason() {
        assertEquals(
            DowngradeReason.EXACT_ALARM_NOT_ALLOWED,
            capabilityDowngradeReason(Level.URGENT, caps(PlatformKind.ANDROID, exact = false)),
        )
    }

    @Test
    fun iosUrgentNeedsAlarmKit() {
        assertEquals(Level.IMPORTANT, capabilityLevel(Level.URGENT, caps(PlatformKind.IOS)))
        assertEquals(
            Level.URGENT,
            capabilityLevel(Level.URGENT, caps(PlatformKind.IOS, alarmKitAvailable = true, alarmKitAuthorized = true)),
        )
        assertEquals(
            Level.IMPORTANT,
            capabilityLevel(Level.URGENT, caps(PlatformKind.IOS, alarmKitAvailable = true, alarmKitAuthorized = false)),
        )
    }

    @Test
    fun iosTimeSensitiveDisabledFallsBackToNormal() {
        assertEquals(
            Level.NORMAL,
            capabilityLevel(Level.IMPORTANT, caps(PlatformKind.IOS, timeSensitive = false)),
        )
        assertEquals(
            Level.URGENT,
            capabilityLevel(
                Level.URGENT,
                caps(PlatformKind.IOS, timeSensitive = false, alarmKitAvailable = true, alarmKitAuthorized = true),
            ),
        )
    }

    @Test
    fun iosUrgentFallbackReasons() {
        assertEquals(
            DowngradeReason.ALARM_KIT_UNAVAILABLE,
            capabilityDowngradeReason(Level.URGENT, caps(PlatformKind.IOS)),
        )
        assertEquals(
            DowngradeReason.ALARM_KIT_NOT_AUTHORIZED,
            capabilityDowngradeReason(Level.URGENT, caps(PlatformKind.IOS, alarmKitAvailable = true)),
        )
        assertNull(
            capabilityDowngradeReason(
                Level.URGENT,
                caps(PlatformKind.IOS, timeSensitive = false, alarmKitAvailable = true, alarmKitAuthorized = true),
            ),
        )
    }

    @Test
    fun noReasonWhenNothingDowngraded() {
        assertNull(
            capabilityDowngradeReason(
                Level.URGENT,
                caps(PlatformKind.IOS, alarmKitAvailable = true, alarmKitAuthorized = true),
            ),
        )
    }
}
