package com.wakequest.app

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.wakequest.app.alarm.AlarmReceiver
import com.wakequest.app.ui.AsleepApp
import com.wakequest.app.ui.theme.AsleepTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val ringingAlarmId = extractRingingAlarmId(intent)
        if (ringingAlarmId != null) {
            showOverLockScreen()
        }

        setContent {
            AsleepTheme {
                AsleepApp(startRingingAlarmId = ringingAlarmId)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A second alarm firing while the app is already open is handled by the nav graph
        // re-collecting; the RingingService drives the actual re-entry via startActivity.
    }

    private fun extractRingingAlarmId(intent: android.content.Intent?): Long? {
        if (intent?.action != AlarmReceiver.ACTION_FIRE) return null
        val id = intent.getLongExtra(AlarmReceiver.EXTRA_ALARM_ID, -1L)
        return if (id == -1L) null else id
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                .requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
