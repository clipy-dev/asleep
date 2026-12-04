package com.wakequest.app.data.repo

import android.content.Context
import com.wakequest.app.alarm.AlarmScheduler
import com.wakequest.app.data.db.AppDatabase
import com.wakequest.app.data.model.Alarm
import kotlinx.coroutines.flow.Flow

/** Single source of truth for alarms: persists to Room AND keeps the OS AlarmManager in sync. */
class AlarmRepository(context: Context) {
    private val dao = AppDatabase.getInstance(context).alarmDao()
    private val scheduler = AlarmScheduler(context)

    fun observeAlarms(): Flow<List<Alarm>> = dao.observeAll()

    suspend fun getAlarm(id: Long): Alarm? = dao.getById(id)

    suspend fun saveAlarm(alarm: Alarm): Long {
        val id = if (alarm.id == 0L) dao.insert(alarm) else {
            dao.update(alarm); alarm.id
        }
        val saved = alarm.copy(id = id)
        if (saved.enabled) scheduler.schedule(saved) else scheduler.cancel(saved)
        return id
    }

    suspend fun deleteAlarm(alarm: Alarm) {
        scheduler.cancel(alarm)
        dao.delete(alarm)
    }

    suspend fun setEnabled(alarm: Alarm, enabled: Boolean) {
        dao.setEnabled(alarm.id, enabled)
        val updated = alarm.copy(enabled = enabled)
        if (enabled) scheduler.schedule(updated) else scheduler.cancel(updated)
    }

    /** Called by AlarmReceiver after it fires a one-shot alarm, to roll it to the next occurrence or disable it. */
    suspend fun rescheduleAfterFire(alarm: Alarm) {
        if (alarm.isRepeating()) {
            scheduler.schedule(alarm)
        } else {
            dao.setEnabled(alarm.id, false)
        }
    }

    suspend fun rescheduleAll() {
        dao.getAllEnabled().forEach { scheduler.schedule(it) }
    }

    /**
     * Minimum next-trigger millis across all enabled alarms, or `null` if none. Used by the
     * home-screen widget to show the "next alarm in …" countdown.
     */
    suspend fun nextScheduledMillis(): Long? =
        dao.getAllEnabled()
            .map { scheduler.nextTriggerMillis(it) }
            .minOrNull()
}
