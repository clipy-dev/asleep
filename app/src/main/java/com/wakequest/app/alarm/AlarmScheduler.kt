package com.wakequest.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.wakequest.app.data.model.Alarm
import java.util.Calendar

/** Wraps AlarmManager: computes the next trigger time for an Alarm and sets/cancels an exact alarm for it. */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedule(alarm: Alarm) {
        val triggerAt = nextTriggerMillis(alarm)
        val pendingIntent = pendingIntentFor(alarm)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            // Caller (UI) is responsible for requesting SCHEDULE_EXACT_ALARM permission;
            // fall back to an inexact-but-close alarm so the feature still mostly works.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            return
        }
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
    }

    fun cancel(alarm: Alarm) {
        alarmManager.cancel(pendingIntentFor(alarm))
    }

    private fun pendingIntentFor(alarm: Alarm): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_FIRE
            putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarm.id)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Next time this alarm should fire: today at hh:mm if still in the future, else tomorrow (or next enabled repeat day). */
    fun nextTriggerMillis(alarm: Alarm): Long {
        val now = Calendar.getInstance()
        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (!alarm.isRepeating()) {
            if (candidate.before(now)) candidate.add(Calendar.DAY_OF_YEAR, 1)
            return candidate.timeInMillis
        }

        // Repeating: walk forward up to 7 days to find the next enabled weekday.
        for (offset in 0..7) {
            val attempt = candidate.clone() as Calendar
            attempt.add(Calendar.DAY_OF_YEAR, offset)
            val dayBit = calendarDayToBit(attempt.get(Calendar.DAY_OF_WEEK))
            val isToday = offset == 0
            if (alarm.dayEnabled(dayBit) && (!isToday || attempt.after(now))) {
                return attempt.timeInMillis
            }
        }
        return candidate.timeInMillis
    }

    private fun calendarDayToBit(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> Alarm.MON
        Calendar.TUESDAY -> Alarm.TUE
        Calendar.WEDNESDAY -> Alarm.WED
        Calendar.THURSDAY -> Alarm.THU
        Calendar.FRIDAY -> Alarm.FRI
        Calendar.SATURDAY -> Alarm.SAT
        else -> Alarm.SUN
    }

    fun hasExactAlarmPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
}
