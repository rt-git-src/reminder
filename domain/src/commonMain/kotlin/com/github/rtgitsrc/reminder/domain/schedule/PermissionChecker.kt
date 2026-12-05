package com.github.rtgitsrc.reminder.domain.schedule

interface PermissionChecker {
    fun canPostNotifications(): Boolean
    fun canScheduleExact(): Boolean
    fun canUseFullScreenAlarm(): Boolean
    fun canUseUrgentAlarm(): Boolean
}
