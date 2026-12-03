package com.wakequest.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One row per calendar day the user interacted with an alarm — the ledger the streak/XP engine reads. */
@Entity(tableName = "wake_events")
data class WakeEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val alarmId: Long,
    val success: Boolean,
    val wokeAtMillis: Long,
    val xpEarned: Int,
    val reactionMillis: Long = 0
)

/** Singleton row (id always 1) holding the player's current progress — read/observed by the whole app. */
@Entity(tableName = "player_progress")
data class PlayerProgress(
    @PrimaryKey val id: Int = 1,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val totalXp: Int = 0,
    val level: Int = 1,
    val gems: Int = 0,
    val lastSuccessEpochDay: Long = -1,
    val freezeTokens: Int = 0,
    /** "Hearts" life total — Duolingo-style stakes for snoozing instead of waking up. */
    val hearts: Int = MAX_HEARTS
) {
    companion object {
        const val MAX_HEARTS = 5
        const val SNOOZE_GEM_COST = 50
        /** Snoozing more than this many times for one wake-up event puts the streak at risk. */
        const val SNOOZE_STREAK_RISK_THRESHOLD = 2
    }
}

data class Reward(
    val id: String,
    val titleRes: Int,
    val descRes: Int,
    val requiredStreak: Int,
    val iconName: String
)

/** Fixed catalog of streak milestones — a Duolingo-style badge ladder. */
object RewardCatalog {
    val rewards = listOf(
        Reward("streak_3", 0, 0, 3, "local_fire_department"),
        Reward("streak_7", 0, 0, 7, "military_tech"),
        Reward("streak_14", 0, 0, 14, "workspace_premium"),
        Reward("streak_30", 0, 0, 30, "emoji_events"),
        Reward("streak_100", 0, 0, 100, "diamond")
    )
}

/** XP curve: level N requires N*100 cumulative XP (simple, predictable, Duolingo-ish). */
fun levelForXp(xp: Int): Int {
    var level = 1
    var threshold = 100
    var remaining = xp
    while (remaining >= threshold) {
        remaining -= threshold
        level++
        threshold += 50
    }
    return level
}
