package com.wakequest.app.alarm

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.wakequest.app.MainActivity
import com.wakequest.app.R
import com.wakequest.app.data.repo.AlarmRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that actually rings: plays the chosen local-music ringtone (or default),
 * vibrates, and shows a full-screen intent to the RingingActivity where the user completes
 * the wake-up mission to dismiss.
 */
class RingingService : Service() {
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var currentAlarmId: Long = -1L
        private set

    companion object {
        const val CHANNEL_ID = "alarm_ringing_channel"
        const val NOTIFICATION_ID = 42
        const val ACTION_STOP = "com.wakequest.app.action.STOP_RINGING"
        const val ACTION_SNOOZE = "com.wakequest.app.action.SNOOZE"
        @Volatile var isRinging: Boolean = false
            private set
    }

    inner class LocalBinder : android.os.Binder() {
        fun getService(): RingingService = this@RingingService
    }
    private val binder = LocalBinder()
    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopRinging(); stopSelf(); return START_NOT_STICKY }
            ACTION_SNOOZE -> { snooze(); return START_NOT_STICKY }
        }

        val alarmId = intent?.getLongExtra(AlarmReceiver.EXTRA_ALARM_ID, -1L) ?: -1L
        currentAlarmId = alarmId
        isRinging = true

        scope.launch {
            val alarm = AlarmRepository(applicationContext).getAlarm(alarmId)
            startForeground(NOTIFICATION_ID, buildNotification(alarm?.label.orEmpty()))
            playSound(alarm?.soundUri)
            if (alarm?.vibrate != false) startVibration()
            // Keep repeating alarms rearmed for their next occurrence right away.
            alarm?.let { AlarmRepository(applicationContext).rescheduleAfterFire(it) }
            launchFullScreenUi(alarmId)
        }
        return START_STICKY
    }

    private fun launchFullScreenUi(alarmId: Long) {
        val uiIntent = Intent(this, MainActivity::class.java).apply {
            action = AlarmReceiver.ACTION_FIRE
            putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(uiIntent)
    }

    private fun playSound(soundUri: String?) {
        runCatching {
            val uri: Uri = soundUri?.let { Uri.parse(it) }
                ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getValidRingtoneUri(this)

            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@RingingService, uri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 800, 500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    fun stopRinging() {
        isRinging = false
        mediaPlayer?.runCatching { stop(); release() }
        mediaPlayer = null
        vibrator?.cancel()
    }

    private fun snooze() {
        stopRinging()
        scope.launch {
            val alarm = AlarmRepository(applicationContext).getAlarm(currentAlarmId) ?: return@launch
            val snoozeMillis = System.currentTimeMillis() + alarm.snoozeMinutes * 60_000L
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = android.app.PendingIntent.getBroadcast(
                applicationContext,
                (alarm.id + 100_000).toInt(),
                Intent(applicationContext, AlarmReceiver::class.java).apply {
                    action = AlarmReceiver.ACTION_FIRE
                    putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarm.id)
                },
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, snoozeMillis, pi)
        }
        stopSelf()
    }

    private fun buildNotification(label: String): Notification {
        val stopIntent = Intent(this, RingingService::class.java).setAction(ACTION_STOP)
        val stopPending = android.app.PendingIntent.getService(
            this, 0, stopIntent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(getString(R.string.notif_alarm_ringing_title))
            .setContentText(label.ifBlank { getString(R.string.notif_alarm_ringing_text) })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .addAction(0, getString(R.string.action_dismiss), stopPending)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_alarm_desc)
                setBypassDnd(true)
                enableVibration(false) // service handles vibration itself
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopRinging()
        scope.cancel()
        super.onDestroy()
    }
}
