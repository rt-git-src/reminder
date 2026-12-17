package com.github.rtgitsrc.reminder.app.android

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.UiAutomation
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.github.rtgitsrc.reminder.domain.backup.BackupLimitExceeded
import com.github.rtgitsrc.reminder.domain.backup.BackupLimits
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.repository.ReminderMutation
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.platform.android.AndroidBackupFileStore
import com.github.rtgitsrc.reminder.platform.android.AndroidNotifications
import com.github.rtgitsrc.reminder.platform.android.EXTRA_ACTION
import com.github.rtgitsrc.reminder.platform.android.EXTRA_REMINDER_ID
import com.github.rtgitsrc.reminder.platform.android.EXTRA_REVISION
import com.github.rtgitsrc.reminder.platform.android.EXTRA_SESSION_TOKEN
import com.github.rtgitsrc.reminder.platform.android.ReminderActionNames
import com.github.rtgitsrc.reminder.platform.android.ReminderActionReceiver
import com.github.rtgitsrc.reminder.platform.android.UrgentAlarmController
import com.github.rtgitsrc.reminder.platform.android.UrgentSessionManager
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.koin.mp.KoinPlatform
import java.io.File
import java.util.UUID
import kotlin.time.Clock

class PrivacyAndBackupTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun reminder(): Reminder {
        val now = Clock.System.now()
        return Reminder(
            id = UUID.randomUUID().toString(),
            title = "PRIVATE medical title",
            notes = "PRIVATE financial note",
            scheduledAt = now,
            timeZone = TimeZone.UTC,
            snoozedUntil = null,
            level = Level.URGENT,
            repeat = null,
            finished = false,
            finishedAt = null,
            updatedAt = now,
            revision = "test-revision",
        )
    }

    @Test
    fun notificationsShowReminderDetailsOnLockScreen() {
        val reminder = reminder()
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue("Grant notification permission before running device tests", manager.areNotificationsEnabled())
        try {
            AndroidNotifications.ensureChannels(context)
            for ([level, silent] in listOf(
                Level.NORMAL to false, Level.IMPORTANT to false,
                Level.URGENT to false, Level.URGENT to true
            )) {
                AndroidNotifications.post(context, reminder, level, silent = silent)
                await {
                    manager.activeNotifications.any {
                        it.tag == AndroidNotifications.tag(reminder.id) &&
                                it.notification.channelId == when {
                            silent -> AndroidNotifications.CHANNEL_URGENT_SILENT
                            level == Level.URGENT -> AndroidNotifications.CHANNEL_URGENT
                            level == Level.IMPORTANT -> AndroidNotifications.CHANNEL_IMPORTANT
                            else -> AndroidNotifications.CHANNEL_NORMAL
                        }
                    }
                }
                val posted = manager.activeNotifications.single { it.tag == AndroidNotifications.tag(reminder.id) }.notification
                assertEquals(Notification.VISIBILITY_PUBLIC, posted.visibility)
                assertEquals(reminder.title, posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
                assertEquals(reminder.notes, posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
                assertEquals(reminder.notes, posted.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
            }
        } finally {
            AndroidNotifications.cancel(context, reminder.id)
        }
    }

    @Test
    fun notificationDoneMarksReminderFinished() = runBlocking {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        assumeFalse("Unlock the emulator before testing notification actions", keyguard.isKeyguardLocked)
        val repository = KoinPlatform.getKoin().get<ReminderRepository>()
        val reminder = repository.insert(reminder().copy(level = Level.NORMAL))
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            AndroidNotifications.ensureChannels(context)
            AndroidNotifications.post(context, reminder, Level.NORMAL)
            await { manager.activeNotifications.any { it.tag == AndroidNotifications.tag(reminder.id) } }
            val posted = manager.activeNotifications.single { it.tag == AndroidNotifications.tag(reminder.id) }.notification
            posted.actions.single { it.title.toString() == "Done" }.actionIntent.send()
            await { runBlocking { repository.get(reminder.id)?.finished == true } }
            await { manager.activeNotifications.none { it.tag == AndroidNotifications.tag(reminder.id) } }
        } finally {
            AndroidNotifications.cancel(context, reminder.id)
            repository.get(reminder.id)?.let { current ->
                repository.mutate(current.id, current.revision) { ReminderMutation.Delete }
            }
        }
    }

    @Test
    fun fileReadEnforcesByteLimitAndUtf8RoundTrips() = runBlocking {
        val file = File(context.cacheDir, "bounded-import-test.yaml")
        val store = AndroidBackupFileStore(context)
        try {
            val handle = Uri.fromFile(file).toString()
            val text = "reminders: []\n# é🙂\n"
            store.write(handle, text)
            assertEquals(text, store.read(handle))
            file.outputStream().use { output ->
                val chunk = ByteArray(8192) { 'x'.code.toByte() }
                repeat(BackupLimits.MAX_BYTES / chunk.size) { output.write(chunk) }
                output.write(1)
            }
            try {
                store.read(handle)
                fail("Oversized input must be rejected")
            } catch (_: BackupLimitExceeded) {
                // Expected: the reader itself enforces the budget before YAML parsing.
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun urgentActivityShowsDetailsWhileLockedAndAfterUnlock() = runBlocking {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        assumeFalse("Use an emulator without a PIN for this automated transition check", keyguard.isDeviceSecure)
        val koin = KoinPlatform.getKoin()
        val repository = koin.get<ReminderRepository>()
        val sessions = koin.get<UrgentSessionManager>()
        assumeTrue("Do not disturb an existing urgent session", sessions.active() == null)
        val reminder = repository.insert(reminder())
        val token = UUID.randomUUID().toString()
        val lockScreenWasDisabled = shell("locksettings get-disabled").trim() == "true"
        val fontScale = shell("settings get system font_scale").trim().takeIf { it.toFloatOrNull() != null } ?: "1.0"
        try {
            shell("locksettings set-disabled false")
            shell("input keyevent KEYCODE_SLEEP")
            await { keyguard.isKeyguardLocked }
            sessions.start(reminder.id, reminder.revision, token)
            context.startActivity(
                Intent(context, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(EXTRA_REMINDER_ID, reminder.id)
                    .putExtra(EXTRA_REVISION, reminder.revision)
                    .putExtra(EXTRA_SESSION_TOKEN, token)
            )
            await {
                if (!visibleText().contains(reminder.notes)) scrollContent()
                visibleText().contains(reminder.notes)
            }
            assertTrue(keyguard.isKeyguardLocked)
            assertTrue(visibleText().contains(reminder.title))
            assertTrue(visibleText().contains(reminder.notes))
            context.sendBroadcast(
                Intent(context, ReminderActionReceiver::class.java)
                    .putExtra(EXTRA_REMINDER_ID, reminder.id)
                    .putExtra(EXTRA_REVISION, reminder.revision)
                    .putExtra(EXTRA_ACTION, ReminderActionNames.DONE)
            )
            SystemClock.sleep(300)
            assertFalse(repository.get(reminder.id)!!.finished)
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            await { !keyguard.isKeyguardLocked && visibleText().contains(reminder.title) }
            shell("settings put system font_scale 1.8")
            instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            await { context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            await { visibleText().contains("Done") }
            await {
                if (!visibleText().contains("Tomorrow")) scrollContent(last = true)
                visibleText().contains("Tomorrow")
            }
        } finally {
            koin.get<UrgentAlarmController>().onActionAccepted(reminder.id, reminder.revision)
            repository.get(reminder.id)?.let { current ->
                repository.mutate(current.id, current.revision) { ReminderMutation.Delete }
            }
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            shell("locksettings set-disabled $lockScreenWasDisabled")
            shell("settings put system font_scale $fontScale")
            instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
    }

    private fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes().decodeToString() }
        }

    private fun visibleText(): String {
        fun text(node: AccessibilityNodeInfo?): String {
            if (node == null) return ""
            return buildString {
                append(node.text?.toString().orEmpty()).append('\n')
                for (index in 0 until node.childCount) append(text(node.getChild(index)))
            }
        }
        return text(instrumentation.uiAutomation.rootInActiveWindow)
    }

    private fun scrollContent(last: Boolean = false) {
        val scrollable = mutableListOf<AccessibilityNodeInfo>()
        fun find(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isScrollable) scrollable += node
            for (index in 0 until node.childCount) find(node.getChild(index))
        }
        find(instrumentation.uiAutomation.rootInActiveWindow)
        (if (last) scrollable.lastOrNull() else scrollable.firstOrNull())
            ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 8_000
        while (!condition()) {
            if (SystemClock.elapsedRealtime() >= deadline) fail("Timed out waiting for device state; visible: ${visibleText()}")
            SystemClock.sleep(100)
        }
    }
}
