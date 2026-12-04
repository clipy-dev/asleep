package com.wakequest.app

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.alarm.AlarmReceiver
import com.wakequest.app.ui.AppViewModelFactory
import com.wakequest.app.ui.AsleepApp
import com.wakequest.app.ui.SettingsViewModel
import com.wakequest.app.ui.screens.onboarding.OnboardingScreen
import com.wakequest.app.ui.theme.AsleepTheme

class MainActivity : ComponentActivity() {

    // Android 13+ requires this to be requested at runtime, or RingingService's foreground
    // notification (and the full-screen alarm UI it triggers) silently never shows.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op either way: the alarm still rings and shows full-screen */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        val ringingAlarmId = extractRingingAlarmId(intent)
        if (ringingAlarmId != null) {
            showOverLockScreen()
        }

        setContent {
            val app = application
            val settingsVm: SettingsViewModel = viewModel(factory = AppViewModelFactory(app))
            val darkMode by settingsVm.darkMode.collectAsState()
            val onboarded by settingsVm.onboarded.collectAsState()
            // The system default is used only until the user picks a mode explicitly in
            // Settings (SettingsRepository defaults darkMode to false = light, matching the
            // explicit light-mode support requested here); once set, it always wins over
            // isSystemInDarkTheme() so Settings' toggle is never silently overridden.
            AsleepTheme(darkTheme = darkMode) {
                // Onboarding (feature #9) shows only the first time; once dismissed, the flag
                // is persisted and the main app is shown from then on. A ringing alarm always
                // skips onboarding — waking up is more important than welcome screens.
                // onboarded is null until DataStore finishes its first read, so we fall through
                // to the main app (no welcome-flash for returning users).
                if (onboarded == false && ringingAlarmId == null) {
                    OnboardingScreen(onComplete = { settingsVm.setOnboarded(true) })
                } else {
                    AsleepApp(startRingingAlarmId = ringingAlarmId)
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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
