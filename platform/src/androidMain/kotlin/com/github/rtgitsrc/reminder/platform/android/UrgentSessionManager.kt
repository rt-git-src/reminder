package com.github.rtgitsrc.reminder.platform.android

import android.content.Context

data class ActiveSession(
    val reminderId: String,
    val revision: String,
    val token: String,
    val stopAtElapsedMillis: Long,
)

/** Minimal platform registration metadata; not a delivery history. */
class UrgentSessionManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("reminder_urgent_session", Context.MODE_PRIVATE)

    @Synchronized
    fun active(): ActiveSession? {
        val id = prefs.getString("id", null) ?: return null
        val revision = prefs.getString("revision", null) ?: return null
        val token = prefs.getString("token", null) ?: return null
        return ActiveSession(id, revision, token, prefs.getLong("stopAt", 0L))
    }

    @Synchronized
    fun start(reminderId: String, revision: String, token: String): ActiveSession? {
        val previous = active()
        prefs.edit()
            .putString("id", reminderId)
            .putString("revision", revision)
            .putString("token", token)
            .putLong("stopAt", android.os.SystemClock.elapsedRealtime() + 5 * 60 * 1000L)
            .apply()
        return previous
    }

    @Synchronized
    fun stop(token: String): ActiveSession? {
        val current = active() ?: return null
        if (current.token != token) return null
        prefs.edit().clear().apply()
        return current
    }

    @Synchronized
    fun clear() {
        prefs.edit().clear().apply()
    }
}

data class PostedNotification(val revision: String, val effectiveMillis: Long)

class NotificationMetaStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("reminder_notifications", Context.MODE_PRIVATE)

    @Synchronized
    fun record(id: String, revision: String, effectiveMillis: Long) {
        prefs.edit().putString(id, "$revision|$effectiveMillis").apply()
    }

    @Synchronized
    fun get(id: String): PostedNotification? {
        val raw = prefs.getString(id, null) ?: return null
        val separator = raw.lastIndexOf('|')
        if (separator <= 0) return null
        val revision = raw.substring(0, separator)
        val millis = raw.substring(separator + 1).toLongOrNull() ?: return null
        return PostedNotification(revision, millis)
    }

    @Synchronized
    fun clear(id: String) {
        prefs.edit().remove(id).apply()
    }

    @Synchronized
    fun ids(): Set<String> = prefs.all.keys.toSet()
}
