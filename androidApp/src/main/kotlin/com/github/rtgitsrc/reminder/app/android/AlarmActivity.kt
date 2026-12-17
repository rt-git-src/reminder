package com.github.rtgitsrc.reminder.app.android

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour
import com.github.rtgitsrc.reminder.platform.android.ACTION_SESSION_ENDED
import com.github.rtgitsrc.reminder.platform.android.EXTRA_REMINDER_ID
import com.github.rtgitsrc.reminder.platform.android.EXTRA_REVISION
import com.github.rtgitsrc.reminder.platform.android.EXTRA_SESSION_TOKEN
import com.github.rtgitsrc.reminder.platform.android.UrgentAlarmController
import com.github.rtgitsrc.reminder.platform.android.UrgentSessionManager
import com.github.rtgitsrc.reminder.ui.alarm.AlarmScreen
import com.github.rtgitsrc.reminder.ui.alarm.AlarmViewModel
import com.github.rtgitsrc.reminder.ui.glass.GlassBackdrop
import com.github.rtgitsrc.reminder.ui.theme.ReminderTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.koin.mp.KoinPlatform
import kotlin.time.Duration.Companion.milliseconds

class AlarmActivity : ComponentActivity() {

    private var sessionToken: String = ""
    private var reminderId: String = ""
    private var revision: String = ""
    private var sessionReceiver: BroadcastReceiver? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        reminderId = intent.getStringExtra(EXTRA_REMINDER_ID).orEmpty()
        revision = intent.getStringExtra(EXTRA_REVISION).orEmpty()
        sessionToken = intent.getStringExtra(EXTRA_SESSION_TOKEN).orEmpty()

        val active = KoinPlatform.getKoin().get<UrgentSessionManager>().active()
        if (active == null || active.token != sessionToken || active.revision != revision) {
            finish()
            return
        }

        startVibration()
        registerSessionReceiver()

        val koin = KoinPlatform.getKoin()
        val settings = koin.get<SettingsStore>()

        setContent {
            val theme by settings.themeColour.collectAsState(initial = ThemeColour.LAVENDER)
            val viewModel = koinViewModel<AlarmViewModel> {
                parametersOf(reminderId, revision)
            }
            val state by viewModel.state.collectAsState()

            LaunchedEffect(Unit) {
                // Local guard while the screen is alive; AlarmManager owns the
                // exact five-minute stop when the screen is closed.
                delay((active.stopAtElapsedMillis - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L).milliseconds)
                koin.get<UrgentAlarmController>().onTimeout(sessionToken)
                finish()
            }

            ReminderTheme(preset = theme) {
                GlassBackdrop {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        val reminder = state.reminder
                        if (reminder != null) {
                            AlarmScreen(
                                reminder = reminder,
                                zone = state.zone,
                                error = state.error,
                                onDone = { afterUnlock { viewModel.done { accepted() } } },
                                onInOneHour = { viewModel.inOneHour { accepted() } },
                                onTomorrow = { afterUnlock { viewModel.tomorrow { accepted() } } },
                                onRepeat = { afterUnlock { viewModel.repeat { accepted() } } },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun accepted() {
        lifecycleScope.launch {
            runCatching {
                KoinPlatform.getKoin()
                    .get<UrgentAlarmController>()
                    .onActionAccepted(reminderId, revision)
            }
            finish()
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 500, 400, 500), 0),
        )
    }

    override fun onStop() {
        stopVibration()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        val active = KoinPlatform.getKoin().get<UrgentSessionManager>().active()
        if (active?.token != sessionToken) finish() else startVibration()
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun registerSessionReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val token = intent.getStringExtra(EXTRA_SESSION_TOKEN)
                if (token != null && token == sessionToken) {
                    stopVibration()
                    finish()
                }
            }
        }
        sessionReceiver = receiver
        val filter = IntentFilter(ACTION_SESSION_ENDED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, filter)
        }
    }

    override fun onDestroy() {
        stopVibration()
        sessionReceiver?.let { runCatching { unregisterReceiver(it) } }
        sessionReceiver = null
        super.onDestroy()
    }

    private fun afterUnlock(action: () -> Unit) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) action() else {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        if (!keyguard.isKeyguardLocked) action()
                    }
                },
            )
        }
    }
}
