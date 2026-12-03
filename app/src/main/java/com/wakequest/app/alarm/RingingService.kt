package com.wakequest.app.alarm

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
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
import androidx.core.app.NotificationManagerCompat
import com.wakequest.app.MainActivity
import com.wakequest.app.R
import com.wakequest.app.data.repo.AlarmRepository
import com.wakequest.app.data.repo.ProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that actually rings: plays the chosen local-music ringtone (or default),
 * vibrates, and triggers the full-screen alarm UI.
 *
 * The full-screen UI is launched the way Android requires for a background service: as a
 * [NotificationCompat.Builder.setFullScreenIntent] on a high-priority (IMPORTANCE_HIGH)
 * notification, never as a direct `startActivity()` call from here — since Android 10,
 * activity starts from a background service are blocked outright except through that
 * specific, OS-sanctioned path. On Android 14+ this additionally requires the user to have
 * approved full-screen notifications for the app (USE_FULL_SCREEN_INTENT is no longer
 * auto-granted); when that is not approved, [NotificationManagerCompat.canUseFullScreenIntent]
 * is false and we fall back to a plain heads-up notification the user taps to dismiss.
 */
class RingingService : Service() {
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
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

        // In-memory only: counts snoozes for the *current* wake-up event per alarm, so the
        // snooze-penalty escalation (gems, then streak/hearts past the 2nd snooze) resets once
        // the player actually wakes up. Lost on process death, which just resets the escalation
        // early — an acceptable trade-off for a feature with no real safety stakes.
        private val snoozeCounts = mutableMapOf<Long, Int>()

        fun clearSnoozeCount(alarmId: Long) {
            snoozeCounts.remove(alarmId)
        }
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
            startForeground(NOTIFICATION_ID, buildNotification(alarmId, alarm?.label.orEmpty()))
            playSound(alarm?.soundUri, alarm?.volume ?: 1.0f)
            if (alarm?.vibrate != false) startVibration()
            // Keep repeating alarms rearmed for their next occurrence right away.
            alarm?.let { AlarmRepository(applicationContext).rescheduleAfterFire(it) }
        }
        return START_STICKY
    }

    private fun playSound(soundUri: String?, volume: Float) {
        runCatching {
            val uri: Uri = soundUri?.let { Uri.parse(it) }
                ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getValidRingtoneUri(this)

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            requestAudioFocus(attributes)

            val clampedVolume = volume.coerceIn(0f, 1f)
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(this@RingingService, uri)
                isLooping = true
                setVolume(clampedVolume, clampedVolume)
                prepare()
                start()
            }
        }
    }

    private fun requestAudioFocus(attributes: AudioAttributes) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    private fun abandonAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        }
        audioFocusRequest = null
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
        abandonAudioFocus()
    }

    private fun snooze() {
        stopRinging()
        val snoozeCount = (snoozeCounts[currentAlarmId] ?: 0) + 1
        snoozeCounts[currentAlarmId] = snoozeCount
        scope.launch {
            val alarm = AlarmRepository(applicationContext).getAlarm(currentAlarmId) ?: return@launch
            ProgressRepository(applicationContext).applySnoozePenalty(snoozeCount)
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

    private fun buildNotification(alarmId: Long, label: String): Notification {
        val stopIntent = Intent(this, RingingService::class.java).setAction(ACTION_STOP)
        val stopPending = android.app.PendingIntent.getService(
            this, 0, stopIntent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val fullScreenIntent = Intent(this, MainActivity::class.java).apply {
            action = AlarmReceiver.ACTION_FIRE
            putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPending = android.app.PendingIntent.getActivity(
            this, alarmId.toInt(), fullScreenIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(getString(R.string.notif_alarm_ringing_title))
            .setContentText(label.ifBlank { getString(R.string.notif_alarm_ringing_text) })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC) // show on the lock screen too
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPending)
            .addAction(0, getString(R.string.action_dismiss), stopPending)

        // On API 34+, canUseFullScreenIntent() reflects the user's explicit grant in Settings
        // (see SettingsScreen's banner). Below that, USE_FULL_SCREEN_INTENT is auto-granted.
        val canFullScreen = Build.VERSION.SDK_INT < 34 ||
            NotificationManagerCompat.from(this).canUseFullScreenIntent()
        if (canFullScreen) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }
        return builder.build()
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
