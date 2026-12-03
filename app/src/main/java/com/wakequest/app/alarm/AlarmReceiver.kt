package com.wakequest.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.wakequest.app.data.repo.AlarmRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives the AlarmManager broadcast and hands off to the foreground RingingService. */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_FIRE = "com.wakequest.app.action.FIRE_ALARM"
        const val ACTION_BOOT_COMPLETED = Intent.ACTION_BOOT_COMPLETED
        const val EXTRA_ALARM_ID = "extra_alarm_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_BOOT_COMPLETED -> {
                // Device rebooted: AlarmManager entries are gone, re-arm everything that's enabled.
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    runCatching { AlarmRepository(context.applicationContext).rescheduleAll() }
                    pendingResult.finish()
                }
            }
            ACTION_FIRE -> {
                val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
                if (alarmId == -1L) return
                val serviceIntent = Intent(context, RingingService::class.java).apply {
                    putExtra(EXTRA_ALARM_ID, alarmId)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
        }
    }
}
