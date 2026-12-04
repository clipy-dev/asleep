package com.wakequest.app.data.repo

import android.content.Context
import com.wakequest.app.data.db.AppDatabase
import com.wakequest.app.data.model.PlayerProgress
import com.wakequest.app.data.model.WakeEvent
import com.wakequest.app.data.model.levelForXp
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Owns the streak + XP game loop. A "success" is the user completing the dismiss
 * mission for an alarm that actually rang at/after its scheduled time (no snooze abuse).
 */
class ProgressRepository(context: Context) {
    private val dao = AppDatabase.getInstance(context).progressDao()

    fun observeProgress(): Flow<PlayerProgress?> = dao.observeProgress()
    fun observeRecentEvents(limit: Int = 30) = dao.observeRecentEvents(limit)
    fun observeEventsSince(sinceEpochDay: Long) = dao.observeSince(sinceEpochDay)

    /** Shortcut for callers that need a non-null snapshot (e.g. the sync layer). */
    suspend fun getProgressOrDefault(): PlayerProgress = dao.getProgress() ?: PlayerProgress()

    suspend fun recordSuccess(alarmId: Long, reactionMillis: Long): PlayerProgress {
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val current = dao.getProgress() ?: PlayerProgress()

        val continuesStreak = current.lastSuccessEpochDay == today - 1 || current.lastSuccessEpochDay == -1L
        val alreadyLoggedToday = current.lastSuccessEpochDay == today
        val newStreak = when {
            alreadyLoggedToday -> current.currentStreak
            continuesStreak -> current.currentStreak + 1
            else -> 1 // streak broken, restart
        }

        val baseXp = 20
        val streakBonus = minOf(newStreak * 2, 40)
        val speedBonus = if (reactionMillis in 0..15_000) 10 else 0
        val xpEarned = baseXp + streakBonus + speedBonus

        val updated = current.copy(
            currentStreak = newStreak,
            bestStreak = maxOf(current.bestStreak, newStreak),
            totalXp = current.totalXp + xpEarned,
            level = levelForXp(current.totalXp + xpEarned),
            gems = current.gems + (if (newStreak % 7 == 0) 5 else 1),
            lastSuccessEpochDay = today
        )
        dao.upsertProgress(updated)
        dao.insertWakeEvent(
            WakeEvent(
                dateEpochDay = today,
                alarmId = alarmId,
                success = true,
                wokeAtMillis = System.currentTimeMillis(),
                xpEarned = xpEarned,
                reactionMillis = reactionMillis
            )
        )
        return updated
    }

    /** Missing a day (no alarm dismissed successfully) breaks the streak unless a freeze token covers it. */
    suspend fun checkAndApplyStreakBreak() {
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val current = dao.getProgress() ?: return
        if (current.lastSuccessEpochDay == -1L) return
        val daysSinceSuccess = today - current.lastSuccessEpochDay
        if (daysSinceSuccess <= 1) return // still within grace (today or yesterday)

        if (current.freezeTokens > 0 && daysSinceSuccess == 2L) {
            dao.upsertProgress(current.copy(freezeTokens = current.freezeTokens - 1))
        } else {
            dao.upsertProgress(current.copy(currentStreak = 0))
        }
    }

    /**
     * Applies the "snooze = stakes" penalty: every snooze costs gems outright. Snoozing more
     * than [PlayerProgress.SNOOZE_STREAK_RISK_THRESHOLD] times for the same wake-up event also
     * puts the streak itself at risk — a freeze token absorbs that one hit automatically if the
     * player has one, otherwise the streak resets to zero and a heart is lost.
     *
     * [snoozeCountForThisAlarm] is the running count of snoozes for the current wake-up event
     * (tracked by the caller — see RingingService's in-memory per-alarm counter).
     */
    suspend fun applySnoozePenalty(snoozeCountForThisAlarm: Int): PlayerProgress {
        val current = dao.getProgress() ?: PlayerProgress()
        var updated = current.copy(gems = maxOf(0, current.gems - PlayerProgress.SNOOZE_GEM_COST))

        if (snoozeCountForThisAlarm > PlayerProgress.SNOOZE_STREAK_RISK_THRESHOLD) {
            updated = if (updated.freezeTokens > 0) {
                updated.copy(freezeTokens = updated.freezeTokens - 1)
            } else {
                updated.copy(currentStreak = 0, hearts = maxOf(0, updated.hearts - 1))
            }
        }
        dao.upsertProgress(updated)
        return updated
    }

    /** Spends gems on a shop item; returns null (no-op) if the player can't afford it. */
    suspend fun trySpendGems(cost: Int): PlayerProgress? {
        val current = dao.getProgress() ?: PlayerProgress()
        if (current.gems < cost) return null
        val updated = current.copy(gems = current.gems - cost)
        dao.upsertProgress(updated)
        return updated
    }

    suspend fun addFreezeToken(): PlayerProgress {
        val current = dao.getProgress() ?: PlayerProgress()
        val updated = current.copy(freezeTokens = current.freezeTokens + 1)
        dao.upsertProgress(updated)
        return updated
    }

    suspend fun refillHearts(): PlayerProgress {
        val current = dao.getProgress() ?: PlayerProgress()
        val updated = current.copy(hearts = PlayerProgress.MAX_HEARTS)
        dao.upsertProgress(updated)
        return updated
    }
}
