package com.github.rtgitsrc.reminder.app.android

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.github.rtgitsrc.reminder.platform.android.ReminderActionReceiver

/** Notification mutations other than snooze pass through device authentication. */
class NotificationActionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = dispatchAction()
                override fun onDismissCancelled() = finish()
                override fun onDismissError() = finish()
            })
        } else {
            dispatchAction()
        }
    }

    private fun dispatchAction() {
        if (!getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            // Activity launch flags have different meanings on broadcasts.
            // Forward only the action payload to the manifest receiver.
            sendBroadcast(Intent(this, ReminderActionReceiver::class.java).apply {
                data = intent.data
                intent.extras?.let { putExtras(it) }
            })
        }
        finish()
    }
}
