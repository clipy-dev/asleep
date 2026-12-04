package com.wakequest.app.alarm

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.wakequest.app.R
import kotlin.math.abs

/**
 * Smart-wake service (feature #7). Started 30 minutes before a smart-wake-enabled alarm; samples
 * the accelerometer at SENSOR_DELAY_UI and fires the ringing alarm as soon as a sustained
 * motion burst is detected (proxy for light sleep / movement in bed). If the window passes
 * without a trigger, the service is torn down and the normal exact-time AlarmReceiver fires
 * the alarm as scheduled.
 *
 * Runs as a foreground service with a low-importance "working in the background" notification
 * so Android doesn't kill it during the 30-minute window.
 */
class SmartWakeService : Service(), SensorEventListener {
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var alarmId: Long = -1L
    private var startedAtMillis: Long = 0L
    // Simple high-pass average of movement magnitude over ~30s — crosses the threshold when
    // the user is moving (rolling in bed, reaching for the phone, etc.).
    private var rollingAvg: Float = 0f
    private var sampleCount: Int = 0

    companion object {
        const val CHANNEL_ID = "smart_wake_channel"
        const val NOTIFICATION_ID = 43
        const val EXTRA_ALARM_ID = "smart_wake_alarm_id"
        private const val WINDOW_MILLIS = 30 * 60 * 1000L
        // Empirical thresholds — tuned for "phone next to pillow" scenario; needs real-device tuning.
        private const val MOVE_THRESHOLD = 2.5f
        private const val MIN_SAMPLES = 50

        fun start(context: Context, alarmId: Long) {
            val i = Intent(context, SmartWakeService::class.java).putExtra(EXTRA_ALARM_ID, alarmId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        alarmId = intent?.getLongExtra(EXTRA_ALARM_ID, -1L) ?: -1L
        startedAtMillis = System.currentTimeMillis()
        startForeground(NOTIFICATION_ID, buildNotification())
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size < 3) return
        val mag = kotlin.math.sqrt(
            event.values[0] * event.values[0] +
                event.values[1] * event.values[1] +
                event.values[2] * event.values[2]
        )
        // High-pass: subtract the running baseline so gravity doesn't dominate the raw sensor.
        rollingAvg = rollingAvg * 0.95f + mag * 0.05f
        val residual = abs(mag - rollingAvg)
        sampleCount++

        val elapsed = System.currentTimeMillis() - startedAtMillis
        if (elapsed > WINDOW_MILLIS) {
            stopSelf()
            return
        }
        if (sampleCount >= MIN_SAMPLES && residual > MOVE_THRESHOLD) {
            // Fire the alarm now — handed off to AlarmReceiver so the rest of the pipeline
            // (ringtone, full-screen UI, snooze counters) works identically to a normal fire.
            val fire = Intent(this, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_FIRE)
                .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            sendBroadcast(fire)
            stopSelf()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) { /* not needed */ }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(getString(R.string.label_smart_wake))
            .setContentText(getString(R.string.label_smart_wake_desc))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.label_smart_wake),
                NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(ch)
        }
    }

    override fun onDestroy() {
        sensorManager?.unregisterListener(this)
        super.onDestroy()
    }
}
