package com.github.rtgitsrc.reminder.app.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.github.rtgitsrc.reminder.app.ReminderApp
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.ui.platform.LocalPermissionUi
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

class MainActivity : ComponentActivity() {

    private val initialEditorId = mutableStateOf<String?>(null)
    private var permissionUi: AndroidPermissionUi? = null
    private var lastCapabilities: Triple<Boolean, Boolean, Boolean>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val ui = AndroidPermissionUi(this)
        permissionUi = ui
        initialEditorId.value = intent?.getStringExtra("reminderId")
        setContent {
            CompositionLocalProvider(LocalPermissionUi provides ui) {
                ReminderApp(initialEditorId = initialEditorId.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialEditorId.value = intent.getStringExtra("reminderId")
    }

    override fun onResume() {
        super.onResume()
        val koin = KoinPlatform.getKoinOrNull() ?: return
        val checker = koin.get<PermissionChecker>()
        val snapshot = Triple(checker.canScheduleExact(), checker.canPostNotifications(), checker.canUseFullScreenAlarm())
        val changed = lastCapabilities != null && lastCapabilities != snapshot
        lastCapabilities = snapshot
        runCatching { koin.get<RefreshBus>().ping() }
        if (changed) {
            lifecycleScope.launch {
                runCatching { koin.get<ReminderActions>().reconcileNow() }
            }
        }
    }
}
